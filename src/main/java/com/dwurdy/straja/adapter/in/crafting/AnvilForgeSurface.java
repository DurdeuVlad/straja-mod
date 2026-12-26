package com.dwurdy.straja.adapter.in.crafting;

import com.dwurdy.straja.adapter.out.minecraft.MinecraftPlayerGateway;
import com.dwurdy.straja.application.service.ArtifactRegistryService;
import com.dwurdy.straja.application.service.ForgeryService;
import com.dwurdy.straja.bootstrap.StrajaRuntime;
import com.dwurdy.straja.domain.model.Tr;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.event.entity.player.AnvilRepairEvent;
import java.util.List;

/**
 * #247 — anvil strike surface for regulated artifacts. {@code seal_stamp}
 * (right slot) + a regulated item (left slot) produces a stamped result:
 * licensed inspectors strike authentic marks (registry-backed, PENDING),
 * everyone else rolls the forgery pyramid.
 *
 * <p>The roll happens ONLY in {@link AnvilRepairEvent} — the take — never in
 * the update preview. Preview shows the unmodified item copy; the physical
 * mark materializes when the strike lands, matching "you see your work when
 * the hammer falls".</p>
 */
public final class AnvilForgeSurface {
    private static final String STAMP = "straja:seal_stamp";
    /** On the preview only: finds the item again after a shift-click moved it. */
    private static final String PENDING_KEY = "StrajaAnvilPending";

    private static String idOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return "";
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    private static String dataOf(ItemStack stack, String key) {
        CustomData data = stack == null ? null : stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? "" : data.copyTag().getString(key);
    }

    public static void onAnvilUpdate(AnvilUpdateEvent event) {
        // createResult runs on both logical sides; only the server plan is
        // authoritative — the client recomputation has no runtime gateway.
        if (event.getPlayer().level().isClientSide()) return;
        StrajaRuntime runtime = StrajaRuntime.get();
        if (runtime == null) return;
        ItemStack left = event.getLeft();
        ItemStack right = event.getRight();
        if (left.isEmpty() || !STAMP.equals(idOf(right))) return;
        String leftId = idOf(left);
        if (!com.dwurdy.straja.domain.model.IdPatterns.matches(
                runtime.policies().artifactRegulatedItemIds, leftId)) return;
        boolean marked = !dataOf(left, ArtifactRegistryService.SERIAL_KEY).isBlank();
        if (marked) {
            // Re-striking a marked item is a refusal, not a new serial.
            event.setCanceled(true);
            return;
        }
        var actor = new MinecraftPlayerGateway(
                event.getPlayer().getServer(), event.getPlayer().getUUID());
        var plan = runtime.forgery().planAnvilStrike(actor, leftId, false);
        if (plan == null) {
            event.setCanceled(true);
            return;
        }
        ItemStack output = left.copy();
        output.setCount(1);
        CustomData.update(DataComponents.CUSTOM_DATA, output, tag -> tag.putString(PENDING_KEY, "1"));
        event.setOutput(output);
        event.setMaterialCost(1);
        // mayPickup requires a positive cost — a zero-XP config would make
        // the result physically untakeable.
        event.setCost(Math.max(1, plan.xpLevels()));
    }

    public static void onAnvilRepair(AnvilRepairEvent event) {
        StrajaRuntime runtime = StrajaRuntime.get();
        if (runtime == null) return;
        ItemStack left = event.getLeft();
        ItemStack right = event.getRight();
        // A shift-click has already moved the item: the event then carries an
        // empty stack, and the struck item waits in the inventory.
        ItemStack output = event.getOutput().isEmpty()
                ? pendingIn(event.getEntity().getInventory()) : event.getOutput();
        if (output.isEmpty() || !STAMP.equals(idOf(right))) return;
        CustomData.update(DataComponents.CUSTOM_DATA, output, tag -> tag.remove(PENDING_KEY));
        String leftId = idOf(left);
        if (!com.dwurdy.straja.domain.model.IdPatterns.matches(
                runtime.policies().artifactRegulatedItemIds, leftId)) return;
        // Re-check the mark at take-time: the input actually consumed gets
        // the final say, not the preview's assumption.
        boolean marked = !dataOf(left, ArtifactRegistryService.SERIAL_KEY).isBlank();
        var actor = new MinecraftPlayerGateway(
                event.getEntity().getServer(), event.getEntity().getUUID());
        var plan = runtime.forgery().planAnvilStrike(actor, leftId, marked);
        if (plan == null) return;

        if (plan.authentic()) {
            String serial = runtime.artifactRegistry()
                    .register(actor, actor, leftId);
            if (serial != null) stamp(output, "#" + serial, serial, null);
        } else {
            ForgeryService.ForgeOutcome outcome =
                    runtime.forgery().forge(actor, leftId);
            if (outcome != null) {
                stamp(output, outcome.marking(), outcome.claimedSerial(),
                        outcome.tier().name());
            }
        }
    }

    private static ItemStack pendingIn(Inventory inventory) {
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!dataOf(stack, PENDING_KEY).isBlank()) return stack;
        }
        return ItemStack.EMPTY;
    }

    /** The physical mark: claim data on the item + a lore line the player
     * (and any inspector who handles it) can read. */
    private static void stamp(ItemStack stack, String marking,
                              String claimedSerial, String tier) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.putString(ArtifactRegistryService.MARK_KEY, marking);
            if (claimedSerial != null) {
                tag.putString(ArtifactRegistryService.SERIAL_KEY, claimedSerial);
            }
            if (tier != null) {
                tag.putString(ForgeryService.TIER_KEY, tier);
            }
        });
        ItemLore lore = stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY);
        List<Component> lines = new java.util.ArrayList<>(lore.lines());
        lines.add(Component.literal(Tr.t("Mark: %s", marking)));
        stack.set(DataComponents.LORE, new ItemLore(lines));
    }

    private AnvilForgeSurface() {}
}
