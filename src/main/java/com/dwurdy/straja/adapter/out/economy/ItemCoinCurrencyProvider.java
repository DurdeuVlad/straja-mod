package com.dwurdy.straja.adapter.out.economy;

import com.dwurdy.straja.application.port.out.CurrencyProvider;
import com.dwurdy.straja.application.port.out.InventoryView;
import com.dwurdy.straja.application.port.out.ItemView;
import com.dwurdy.straja.application.port.out.PlayerGateway;
import com.dwurdy.straja.domain.model.ItemSpec;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/**
 * Physical coin economy backed by configured item IDs ([economy] config).
 * Default denominations (64:1 ladder, §10): bronze=1, brass=64,
 * silver=4096, gold=262144 (Straja's own coins), but any registered item
 * IDs work.
 * Withdrawals are exact-change aware; deposits carry payout receipts.
 */
public class ItemCoinCurrencyProvider implements CurrencyProvider {
    public static final String RECEIPT_TAG = "StrajaPayoutId";

    private final java.util.function.Supplier<Map<Integer, String>> denominationsSource;

    /**
     * The denomination table is resolved per call so runtime policy overrides
     * ({@code /straja policy set economy.coinItems …}) reach payouts without a
     * restart.
     */
    public ItemCoinCurrencyProvider(java.util.function.Supplier<Map<Integer, String>> denominationsSource) {
        this.denominationsSource = denominationsSource;
    }

    private TreeMap<Integer, String> denominationsTable() {
        return new TreeMap<>(denominationsSource.get());
    }

    /** A receipt only has to outlive the retries of its own payout. */
    private static final long RECEIPT_LIFETIME_NANOS = java.time.Duration.ofMinutes(10).toNanos();

    /** Payouts completed since the server started; a crash keeps its receipts. */
    private final Map<String, Long> completedPayouts = new java.util.concurrent.ConcurrentHashMap<>();

    @Override public String name() { return "configured coin items"; }

    @Override public boolean available() {
        for (String id : denominationsTable().values()) {
            ResourceLocation location = new ResourceLocation(id);
            var item = BuiltInRegistries.ITEM.getOptional(location);
            if (item.isEmpty() || item.get() == net.minecraft.world.item.Items.AIR) return false;
        }
        return true;
    }

    @Override public Map<Integer, String> denominations() { return denominationsTable(); }

    @Override public int balanceOf(PlayerGateway player) {
        InventoryView inventory = player.inventory();
        if (inventory == null) return 0;
        int total = 0;
        for (var entry : denominationsTable().entrySet()) {
            total += inventory.countOf(entry.getValue()) * entry.getKey();
        }
        return total;
    }

    /**
     * Exact-change withdrawal: descending denominations, then breaks one
     * smallest larger coin and returns change. Fails closed — either the full
     * amount leaves or nothing does. The plan (whole coins + break coin) is
     * computed without mutating; after extraction the change is checked against
     * the freed slots, and any delivery failure reclaims the change and rolls
     * the extracted coins back.
     */
    @Override public Withdrawal withdraw(PlayerGateway player, int amount) {
        InventoryView inventory = player.inventory();
        if (inventory == null) return Withdrawal.failed("unavailable");
        if (amount <= 0) return Withdrawal.ok(0);
        if (balanceOf(player) < amount) return Withdrawal.failed("insufficient_funds");

        // Plan pass 1 without mutating: whole coins descending, never overpaying.
        int remaining = amount;
        var planned = new java.util.LinkedHashMap<Integer, Integer>();
        for (var entry : denominationsTable().descendingMap().entrySet()) {
            int value = entry.getKey();
            int take = Math.min(inventory.countOf(entry.getValue()), remaining / value);
            if (take > 0) {
                planned.merge(value, take, Integer::sum);
                remaining -= take * value;
            }
        }

        // Plan the break coin: smallest denomination that covers the remainder,
        // accounting for coins already planned for removal.
        Integer breakValue = null;
        int change = 0;
        if (remaining > 0) {
            for (var entry : denominationsTable().entrySet()) {
                int unplanned = inventory.countOf(entry.getValue())
                        - planned.getOrDefault(entry.getKey(), 0);
                if (entry.getKey() >= remaining && unplanned > 0) {
                    breakValue = entry.getKey();
                    break;
                }
            }
            if (breakValue == null) return Withdrawal.failed("exact_change_unavailable");
            change = breakValue - remaining;
        }
        List<ItemSpec> changeStacks = change > 0 ? stacksFor(change, null) : List.of();

        // Execute the plan. A shortfall or failed change delivery rolls every
        // extracted coin back so the atomic contract always holds.
        var extracted = new java.util.ArrayList<ItemSpec>();
        for (var entry : planned.entrySet()) {
            String itemId = denominationsTable().get(entry.getKey());
            int toRemove = entry.getValue();
            for (int slot = 0; slot < inventory.slots() && toRemove > 0; slot++) {
                ItemView stack = inventory.stackAt(slot);
                if (stack.isEmpty() || !itemId.equals(stack.id())) continue;
                int took = inventory.extract(slot, Math.min(stack.count(), toRemove)).count();
                if (took > 0) extracted.add(ItemSpec.of(itemId, took));
                toRemove -= took;
            }
            if (toRemove > 0) {
                restore(player, extracted);
                return Withdrawal.failed("exact_change_unavailable");
            }
        }
        if (breakValue != null) {
            String itemId = denominationsTable().get(breakValue);
            boolean broke = false;
            for (int slot = 0; slot < inventory.slots(); slot++) {
                ItemView stack = inventory.stackAt(slot);
                if (stack.isEmpty() || !itemId.equals(stack.id())) continue;
                if (inventory.extract(slot, 1).count() == 1) {
                    extracted.add(ItemSpec.of(itemId, 1));
                    broke = true;
                }
                break;
            }
            if (!broke) {
                restore(player, extracted);
                return Withdrawal.failed("exact_change_unavailable");
            }
        }
        // The change may reuse slots just freed by extraction.
        if (!inventory.canReceive(changeStacks)) {
            restore(player, extracted);
            return Withdrawal.failed("inventory_full");
        }
        var delivered = new java.util.ArrayList<ItemSpec>();
        for (ItemSpec stack : changeStacks) {
            if (!player.giveVerified(stack)) {
                reclaimDelivered(inventory, delivered);
                restore(player, extracted);
                return Withdrawal.failed("change_delivery_failed");
            }
            delivered.add(stack);
        }
        return Withdrawal.ok(amount);
    }

    /** Returns previously extracted coins; the freed space still exists. */
    private void restore(PlayerGateway player, List<ItemSpec> extracted) {
        for (ItemSpec spec : extracted) player.giveVerified(spec);
    }

    /** Takes back partially delivered change stacks (fungible, tag-free). */
    private void reclaimDelivered(InventoryView inventory, List<ItemSpec> delivered) {
        for (ItemSpec spec : delivered) {
            int remaining = spec.count();
            for (int slot = 0; slot < inventory.slots() && remaining > 0; slot++) {
                ItemView stack = inventory.stackAt(slot);
                if (stack.isEmpty() || !spec.id().equals(stack.id())
                        || !spec.customData().equals(stack.customData())) continue;
                remaining -= inventory.extract(slot, Math.min(stack.count(), remaining)).count();
            }
        }
    }

    /** Denomination stacks needed to pay out {@code amount}. */
    private List<ItemSpec> stacksFor(int amount, String payoutId) {
        int remaining = amount;
        List<ItemSpec> stacks = new java.util.ArrayList<>();
        for (var entry : denominationsTable().descendingMap().entrySet()) {
            int count = remaining / entry.getKey();
            if (count <= 0) continue;
            ItemSpec spec = ItemSpec.of(entry.getValue(), count);
            if (payoutId != null) spec = spec.withData(RECEIPT_TAG, payoutId);
            stacks.add(spec);
            remaining %= entry.getKey();
        }
        return stacks;
    }

    @Override public boolean tidy(PlayerGateway player) {
        InventoryView inventory = player.inventory();
        int total = balanceOf(player);
        if (inventory == null || total <= 0) return false;
        List<ItemSpec> sorted = stacksFor(total, null);
        if (isTidy(inventory, sorted)) return false;
        return exchange(player, inventory, null, sorted);
    }

    /** True when the coins already are exactly {@code sorted}, one receipt-free stack each. */
    private boolean isTidy(InventoryView inventory, List<ItemSpec> sorted) {
        var held = new java.util.HashMap<String, Integer>();
        for (int slot = 0; slot < inventory.slots(); slot++) {
            ItemView stack = inventory.stackAt(slot);
            if (!denominationsTable().containsValue(stack.id())) continue;
            if (stack.data(RECEIPT_TAG) != null || held.containsKey(stack.id())) return false;
            held.put(stack.id(), stack.count());
        }
        return sorted.stream().allMatch(spec -> held.getOrDefault(spec.id(), 0) == spec.count())
                && held.size() == sorted.size();
    }

    @Override public boolean breakCoin(PlayerGateway player, String itemId) {
        InventoryView inventory = player.inventory();
        Integer value = denominationsTable().entrySet().stream()
                .filter(entry -> entry.getValue().equals(itemId))
                .map(Map.Entry::getKey).findFirst().orElse(null);
        if (inventory == null || value == null) return false;
        var smaller = denominationsTable().lowerEntry(value);
        if (smaller == null || value % smaller.getKey() != 0) return false;
        return exchange(player, inventory, itemId,
                List.of(ItemSpec.of(smaller.getValue(), value / smaller.getKey())));
    }

    /**
     * Swaps coins for {@code replacement} of the same value: one {@code itemId}
     * coin, or every coin when it is null. The taken stacks go back unchanged
     * when the replacement does not fit.
     */
    private boolean exchange(PlayerGateway player, InventoryView inventory, String itemId,
                             List<ItemSpec> replacement) {
        var taken = new java.util.ArrayList<ItemSpec>();
        for (int slot = 0; slot < inventory.slots(); slot++) {
            ItemView stack = inventory.stackAt(slot);
            boolean matches = itemId != null ? itemId.equals(stack.id())
                    : denominationsTable().containsValue(stack.id());
            if (stack.isEmpty() || !matches) continue;
            ItemView removed = inventory.extract(slot, itemId != null ? 1 : stack.count());
            taken.add(new ItemSpec(removed.id(), removed.count(), stack.customData(), null));
            if (itemId != null) break;
        }
        if (taken.isEmpty()) return false;
        if (!inventory.canReceive(replacement)) {
            restore(player, taken);
            return false;
        }
        var delivered = new java.util.ArrayList<ItemSpec>();
        for (ItemSpec stack : replacement) {
            if (!player.giveVerified(stack)) {
                reclaimDelivered(inventory, delivered);
                restore(player, taken);
                return false;
            }
            delivered.add(stack);
        }
        return true;
    }

    @Override public Deposit deposit(PlayerGateway player, int amount, String payoutId) {
        if (amount < 0) return Deposit.failed("invalid_amount");
        if (payoutId != null && hasReceipt(player, payoutId, amount)) {
            return Deposit.ok(0); // replay: already delivered
        }
        if (payoutId != null && hasAnyReceipt(player, payoutId)) {
            return Deposit.failed("partial_receipt_requires_review");
        }
        dropSpentReceipts(player);
        List<ItemSpec> stacks = stacksFor(amount, payoutId);
        InventoryView inventory = player.inventory();
        if (inventory == null || !inventory.canReceive(stacks)) return Deposit.failed("inventory_full");
        int delivered = 0;
        for (ItemSpec stack : stacks) {
            if (!player.giveVerified(stack)) {
                reclaimDelivered(player.inventory(), payoutId);
                return new Deposit(false, 0, "delivery_failed_at_denomination");
            }
            delivered += stack.count() * denominationsTable().entrySet().stream()
                    .filter(entry -> entry.getValue().equals(stack.id()))
                    .mapToInt(Map.Entry::getKey).findFirst().orElse(0);
        }
        if (payoutId != null) completedPayouts.put(payoutId, System.nanoTime());
        return Deposit.ok(delivered);
    }

    /** Untags coins of payouts completed long ago, so that pay stacks in the purse. */
    private void dropSpentReceipts(PlayerGateway player) {
        long now = System.nanoTime();
        InventoryView inventory = player.inventory();
        if (inventory == null) return;
        for (int slot = 0; slot < inventory.slots(); slot++) {
            ItemView stack = inventory.stackAt(slot);
            String payoutId = stack.data(RECEIPT_TAG);
            Long completed = payoutId == null ? null : completedPayouts.get(payoutId);
            if (completed == null || now - completed < RECEIPT_LIFETIME_NANOS
                    || !denominationsTable().containsValue(stack.id())) continue;
            ItemView coins = inventory.extract(slot, stack.count());
            player.giveVerified(ItemSpec.of(coins.id(), coins.count()));
        }
        completedPayouts.values().removeIf(completed -> now - completed > 24 * 6 * RECEIPT_LIFETIME_NANOS);
    }

    @Override public boolean hasReceipt(PlayerGateway player, String payoutId) {
        return hasAnyReceipt(player, payoutId);
    }

    @Override public boolean hasReceipt(PlayerGateway player, String payoutId, int expectedAmount) {
        if (expectedAmount < 0) return false;
        InventoryView inventory = player.inventory();
        if (inventory == null) return false;
        int total = 0;
        for (var entry : denominationsTable().entrySet()) {
            for (int slot = 0; slot < inventory.slots(); slot++) {
                ItemView stack = inventory.stackAt(slot);
                if (entry.getValue().equals(stack.id()) && payoutId.equals(stack.data(RECEIPT_TAG)))
                    total += stack.count() * entry.getKey();
            }
        }
        return total == expectedAmount;
    }

    private boolean hasAnyReceipt(PlayerGateway player, String payoutId) {
        InventoryView inventory = player.inventory();
        if (inventory == null) return false;
        for (int slot = 0; slot < inventory.slots(); slot++) {
            if (payoutId.equals(inventory.stackAt(slot).data(RECEIPT_TAG))) return true;
        }
        return false;
    }

    /** Removes only this payout's tagged stacks after a non-atomic provider failure. */
    private void reclaimDelivered(InventoryView inventory, String payoutId) {
        if (inventory == null || payoutId == null) return;
        for (int slot = 0; slot < inventory.slots(); slot++) {
            ItemView stack = inventory.stackAt(slot);
            if (payoutId.equals(stack.data(RECEIPT_TAG))) inventory.extract(slot, stack.count());
        }
    }
}
