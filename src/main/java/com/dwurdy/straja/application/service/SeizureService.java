package com.dwurdy.straja.application.service;

import com.dwurdy.straja.application.StrajaContext;
import com.dwurdy.straja.application.port.out.PlayerGateway;
import com.dwurdy.straja.domain.model.HeldStack;
import com.dwurdy.straja.domain.model.LawCheckpointRecord;
import com.dwurdy.straja.domain.model.LawCheckpointStore;
import com.dwurdy.straja.domain.model.PrisonerRegisterRecord;
import com.dwurdy.straja.domain.model.PrisonerStatus;
import com.dwurdy.straja.domain.model.SeizedStack;
import com.dwurdy.straja.domain.model.SnapshotItem;
import com.dwurdy.straja.domain.model.StoragePoint;
import com.dwurdy.straja.domain.model.Tr;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import com.dwurdy.straja.domain.model.AuditActions;
import com.dwurdy.straja.domain.model.AuditResults;

/**
 * LAW-004 seizure engine: the authoritative arrest-time inventory pipeline.
 * Every carried stack is confiscated via {@code DeepScanGateway.seizeAll}
 * (nested containers travel inside the parent's serialized data), then
 * routed by classification — contraband into the checkpoint's evidence
 * chest chain, personal goods into the prisoner's assigned locker chests.
 *
 * <p>Conservation invariants (prototype {@code cpSeizeAll}/{@code cpPourPChest}
 * parity): a stack is placed into containers first; leftover count overflows
 * to the next destination in the chain; anything no container accepts is
 * dropped as an item entity beside the last evidence point — never voided,
 * never silently kept on the prisoner.</p>
 */
public final class SeizureService {
    private final StrajaContext ctx;
    private final AuditService audit;

    public SeizureService(StrajaContext ctx, AuditService audit) {
        this.ctx = ctx;
        this.audit = audit;
    }

    /**
     * Booking-time seizure. Upserts the register record (status, locker,
     * summary, snapshot fallback), writes it, and hands the prisoner the
     * written confiscation report. Returns the record so callers can chain.
     */
    public PrisonerRegisterRecord onArrest(PlayerGateway target, LawCheckpointRecord site,
                                           String reason) {
        if (target == null) return null;
        String uuid = target.uuid() == null ? "" : target.uuid().toString();
        long now = ctx.clock().nowMillis();
        var reg = ctx.prisonerRegister().read();
        var rec = uuid.isEmpty() ? reg.prisonerByName(target.name()) : reg.prisoner(uuid);
        if (rec == null) {
            rec = new PrisonerRegisterRecord(uuid, target.name(), reason == null ? "" : reason);
            reg.put(rec);
        }
        if (rec.releasedAt > 0 || rec.status.isReleased()) {
            // Fresh booking after a release: the evidentiary snapshot belongs
            // to THIS arrest — a stale snapshot/summary would misattribute
            // the prior arrest's belongings to the new seizure. A stale camp
            // assignment or labor balance would also corrupt the new custody:
            // an old camp id misroutes recapture, and a carried-over balance
            // could meet the freedom price on the first tick.
            rec.arrestSnapshot.clear();
            rec.confiscatedSummary.clear();
            rec.assignedCampId = "";
            rec.laborAccount = 0;
        }
        rec.status = PrisonerStatus.IN_CELL;
        rec.priorGameMode = safeGameMode(target);
        rec.detaineeUuid = uuid.isEmpty() ? rec.detaineeUuid : uuid;
        rec.detaineeName = target.name();
        if (reason != null && !reason.isBlank()) rec.detentionReason = reason;
        if (site != null) rec.arrestSite = site.id;
        rec.bookedAt = now;
        rec.releasedAt = 0;
        rec.arrestCount++;

        var stacks = ctx.deepScan().seizeAll(target.uuid());
        var checkpoints = ctx.lawCheckpoints().read();
        int contraband = 0, personal = 0, dropped = 0;
        List<String> contrabandLines = new ArrayList<>();
        for (SeizedStack stack : stacks) {
            if (stack == null || stack.count() <= 0
                    || stack.itemId() == null || stack.itemId().isBlank()) continue;
            try {
                boolean illegal = checkpoints.isIllegal(site, stack.itemId())
                        || containsContraband(stack, site, checkpoints);
                if (!illegal) {
                    personal += stack.count();
                    keepPersonal(rec, stack);
                    continue;
                }
                contraband += stack.count();
                contrabandLines.add(stack.count() + " x " + stack.itemId());
                int leftover = routeEvidence(site, checkpoints, stack);
                if (leftover > 0) {
                    dropped += leftover;
                    dropAtEvidenceOrPlayer(target, site, checkpoints,
                            stack, leftover);
                }
            } catch (RuntimeException ex) {
                // A broken container must never void a seized stack — drop
                // the whole count at the prisoner instead.
                dropped += stack.count();
                try {
                    dropAtEvidenceOrPlayer(target, site, checkpoints,
                            stack, stack.count());
                } catch (RuntimeException ignored) {}
                audit.record(AuditActions.SEIZURE_ROUTE_FAILURE, "system", "", target.name(),
                        uuid, AuditResults.FAIL, stack.itemId() + " x" + stack.count());
            }
        }

        // Checkpoint arrests write the richer deep-scan snapshot themselves
        // (nested rows included); officer arrests fall back to seized rows.
        if (site == null && rec.arrestSnapshot.isEmpty()) {
            for (SeizedStack s : stacks) {
                if (s != null && s.count() > 0 && !s.itemId().isBlank()) {
                    rec.arrestSnapshot.add(new SnapshotItem(s.slotPath(), s.itemId(),
                            s.count(), s.snbt(), s.itemId()));
                }
            }
        }
        if (!contrabandLines.isEmpty()) {
            rec.confiscatedSummary = new ArrayList<>(contrabandLines);
        }
        rec.confiscatedFully = dropped == 0;
        reg.legacyWantedUntil().remove(uuid);
        ctx.prisonerRegister().write(reg);
        audit.record(AuditActions.SEIZURE, "system", "", target.name(), uuid, AuditResults.SUCCESS,
                "contraband=" + contraband + " personal=" + personal
                        + " dropped=" + dropped + " lockers=" + rec.personalLocker.size());
        giveReport(target, rec, site, contraband, personal, dropped);
        return rec;
    }

    /**
     * Restores locker belongings on release. Online prisoners get items
     * poured straight into the inventory (overflow drops at their feet —
     * prototype {@code cpGivePlayer}); an offline release keeps the locker
     * reservation under {@code pendingLockers} so a later login collects it.
     * Mutates {@code rec} inside the caller's {@code reg} so a single write
     * commits status, locker clear and pending reservation atomically.
     */
    public void releaseLocker(com.dwurdy.straja.domain.model.PrisonerRegisterStore reg,
                              PlayerGateway target, PrisonerRegisterRecord rec) {
        if (rec == null) return;
        if (rec.personalLocker == null) rec.personalLocker = new ArrayList<>();
        if (rec.heldGoods == null) rec.heldGoods = new ArrayList<>();
        if (rec.personalLocker.isEmpty() && rec.heldGoods.isEmpty()) return;
        if (target == null || !target.isOnline()) {
            reg.reserveGoods(rec.detaineeUuid, rec.heldGoods);
            rec.heldGoods = new ArrayList<>();
            if (rec.personalLocker.isEmpty()) return;
            reg.reserveLockers(rec.detaineeUuid, rec.personalLocker.stream()
                    .map(StoragePoint::key).toList());
            rec.personalLocker = new ArrayList<>();
            return;
        }
        int restored = 0;
        for (StoragePoint point : rec.personalLocker) {
            if (point == null) continue;
            for (SeizedStack stack : ctx.containers().drain(
                    point.dimension(), point.x(), point.y(), point.z())) {
                target.giveStack(stack.itemId(), stack.count(), stack.snbt());
                restored += stack.count();
            }
        }
        restored += giveBack(target, rec.heldGoods);
        rec.personalLocker = new ArrayList<>();
        rec.heldGoods = new ArrayList<>();
        audit.record(AuditActions.LOCKER_RELEASE, "system", "", target.name(),
                uuidOf(target), AuditResults.SUCCESS, "restored=" + restored);
    }

    /**
     * DEBT-2 (#235) custody levy: pulls coin stacks worth up to {@code
     * maxValue} base units out of the prisoner's seized assets — personal
     * locker chests first, then the pending-locker reservations parked for
     * an offline release. Coins leave value-first (largest denominations
     * first); when exact change is impossible the smallest covering coin is
     * broken and the change is poured back into the same chest (overflow
     * drops beside it — never voided). Returns the value actually taken.
     */
    public int extractCustodyCoins(String targetUuid, int maxValue) {
        if (targetUuid == null || targetUuid.isBlank() || maxValue <= 0) return 0;
        var denominations = new java.util.TreeMap<>(ctx.currency().denominations());
        if (denominations.isEmpty()) return 0;
        var reg = ctx.prisonerRegister().read();
        int extracted = 0;
        var rec = reg.prisoner(targetUuid);
        if (rec != null && rec.personalLocker != null) {
            for (StoragePoint point : rec.personalLocker) {
                if (extracted >= maxValue) break;
                extracted += extractChestCoins(point, maxValue - extracted, denominations);
            }
        }
        var pending = reg.pendingLockers().get(targetUuid);
        if (extracted < maxValue && pending != null) {
            for (String key : pending) {
                if (extracted >= maxValue) break;
                extracted += extractChestCoins(StoragePoint.fromKey(key),
                        maxValue - extracted, denominations);
            }
        }
        int fromChests = extracted;
        if (rec != null) extracted += extractHeldCoins(rec.heldGoods, maxValue - extracted, denominations);
        extracted += extractHeldCoins(reg.pendingGoods().get(targetUuid), maxValue - extracted, denominations);
        if (extracted > fromChests) ctx.prisonerRegister().write(reg);
        return extracted;
    }

    /** The same levy on goods the office keeps: whole coins first, then one larger coin with change. */
    private static int extractHeldCoins(List<HeldStack> goods, int maxValue,
                                        java.util.TreeMap<Integer, String> denominations) {
        if (goods == null || maxValue <= 0) return 0;
        int remaining = maxValue;
        for (var entry : denominations.descendingMap().entrySet()) {
            int value = entry.getKey();
            if (value > 0) remaining -= takeHeld(goods, entry.getValue(), remaining / value) * value;
        }
        for (var entry : denominations.tailMap(remaining).entrySet()) {
            if (remaining <= 0 || takeHeld(goods, entry.getValue(), 1) != 1) continue;
            int change = entry.getKey() - remaining;
            remaining = 0;
            for (var coin : denominations.descendingMap().entrySet()) {
                int count = coin.getKey() <= 0 ? 0 : change / coin.getKey();
                if (count > 0) goods.add(new HeldStack(coin.getValue(), count, ""));
                change -= count * coin.getKey();
            }
        }
        return maxValue - remaining;
    }

    private static int takeHeld(List<HeldStack> goods, String itemId, int want) {
        int taken = 0;
        for (HeldStack held : goods) {
            if (taken >= want) break;
            if (!itemId.equals(held.itemId)) continue;
            int take = Math.min(held.count, want - taken);
            held.count -= take;
            taken += take;
        }
        goods.removeIf(held -> held.count <= 0);
        return taken;
    }

    /** Levy extraction on one chest: whole coins descending, then one break-coin with change back. */
    private int extractChestCoins(StoragePoint point, int maxValue,
                                  java.util.TreeMap<Integer, String> denominations) {
        if (point == null || maxValue <= 0) return 0;
        String dim = point.dimension();
        int x = point.x(), y = point.y(), z = point.z();
        if (!ctx.containers().isContainer(dim, x, y, z)) return 0;
        int remaining = maxValue;
        int extracted = 0;
        for (var entry : denominations.descendingMap().entrySet()) {
            if (remaining <= 0) break;
            int value = entry.getKey();
            if (value <= 0) continue;
            int want = remaining / value;
            if (want <= 0) continue;
            int removed = ctx.containers().remove(dim, x, y, z, entry.getValue(), want);
            extracted += removed * value;
            remaining -= removed * value;
        }
        if (remaining > 0) {
            // Exact change failed — break the smallest coin that covers the
            // remainder and pour the difference back into the same locker.
            for (var entry : denominations.entrySet()) {
                int value = entry.getKey();
                if (value < remaining) continue;
                if (ctx.containers().remove(dim, x, y, z, entry.getValue(), 1) != 1) continue;
                extracted += remaining;
                int change = value - remaining;
                remaining = 0;
                for (var changeEntry : denominations.descendingMap().entrySet()) {
                    if (change <= 0) break;
                    int count = change / changeEntry.getKey();
                    if (count <= 0) continue;
                    int leftover = ctx.containers().insert(dim, x, y, z,
                            changeEntry.getValue(), count);
                    // -1 = hard failure (nothing went in) — spill it all.
                    int spilled = leftover < 0 ? count : leftover;
                    if (spilled > 0) {
                        ctx.containers().dropItem(dim, x, y, z,
                                changeEntry.getValue(), spilled);
                    }
                    change -= (count - spilled) * changeEntry.getKey();
                }
                break;
            }
        }
        return extracted;
    }

    /** Delivers lockers and kept goods reserved for a player who was released while offline. */
    public void deliverPendingLockers(PlayerGateway target) {
        if (target == null || target.uuid() == null) return;
        var reg = ctx.prisonerRegister().read();
        var keys = reg.drainPendingLockers(target.uuid().toString());
        var goods = reg.pendingGoods().remove(target.uuid().toString());
        if (keys.isEmpty() && goods == null) return;
        int restored = giveBack(target, goods);
        for (String key : keys) {
            StoragePoint point = StoragePoint.fromKey(key);
            if (point == null) continue;
            for (SeizedStack stack : ctx.containers().drain(
                    point.dimension(), point.x(), point.y(), point.z())) {
                target.giveStack(stack.itemId(), stack.count(), stack.snbt());
                restored += stack.count();
            }
        }
        ctx.prisonerRegister().write(reg);
        if (restored > 0) {
            target.tell(Tr.t("Bunurile tale personale au fost restituite."));
            audit.record(AuditActions.LOCKER_RELEASE, "system", "", target.name(),
                    uuidOf(target), AuditResults.SUCCESS, "pending restored=" + restored);
        }
    }

    /**
     * LAW-006 exit-gate confiscation: pulls every inventory stack whose item
     * id is on {@code itemIds} (the checkpoint's ban/illegal hit-list) out of
     * the prisoner's hands and into the site's evidence chain. Leftovers and
     * failures drop at the player — confiscation never voids items.
     * Returns the count actually removed from the inventory.
     */
    public int confiscateItems(PlayerGateway target, LawCheckpointRecord site,
                               java.util.Collection<String> itemIds) {
        if (target == null || !target.isOnline()
                || itemIds == null || itemIds.isEmpty()) return 0;
        var inv = target.inventory();
        if (inv == null) return 0;
        var checkpoints = ctx.lawCheckpoints().read();
        var wanted = new java.util.HashSet<String>(itemIds);
        int seized = 0, dropped = 0;
        for (int slot = 0; slot < inv.slots(); slot++) {
            var stack = inv.stackAt(slot);
            if (stack == null || stack.count() <= 0 || stack.id() == null) continue;
            String snbt = inv.snbtAt(slot);
            // A container stack (shulker, bundle) holding a wanted item is
            // seized whole — the deep scan already proved the id lives inside
            // its SNBT, so leaving it would let the ore walk out the gate.
            if (!wanted.contains(stack.id())
                    && (snbt == null || wanted.stream().noneMatch(snbt::contains))) {
                continue;
            }
            var taken = inv.extract(slot, stack.count());
            if (taken == null || taken.count() <= 0) continue;
            seized += taken.count();
            var seized_ = new SeizedStack("inv/" + slot, taken.id(), taken.count(),
                    snbt, List.of());
            int leftover;
            try {
                leftover = routeEvidence(site, checkpoints, seized_);
            } catch (RuntimeException ex) {
                leftover = taken.count();
            }
            if (leftover > 0) {
                dropped += leftover;
                try {
                    dropAtEvidenceOrPlayer(target, site, checkpoints, seized_, leftover);
                } catch (RuntimeException ignored) {}
            }
        }
        if (seized > 0) {
            audit.record(AuditActions.CAMP_EXIT_SEIZURE, "system", "", target.name(),
                    uuidOf(target), AuditResults.SUCCESS,
                    "site=" + (site == null ? "" : site.id)
                            + " seized=" + seized + " dropped=" + dropped);
        }
        return seized;
    }

    /**
     * #248 — targeted forgery seizure: pulls exactly the stacks the
     * detector flagged, identified by snapshot slot paths. A nested path
     * seizes its top-level container (the evidence chain keeps the bag
     * whole); a stack that no longer matches the flagged id is left alone —
     * the scan is stale the moment hands move. Returns count removed.
     */
    public int seizeFlagged(PlayerGateway target, LawCheckpointRecord site,
                            java.util.List<com.dwurdy.straja.domain.model.SnapshotItem> flagged) {
        if (target == null || !target.isOnline() || flagged == null || flagged.isEmpty()) {
            return 0;
        }
        var inv = target.inventory();
        if (inv == null) return 0;
        var checkpoints = ctx.lawCheckpoints().read();
        int seized = 0, dropped = 0;
        java.util.Set<Integer> handled = new java.util.HashSet<>();
        for (var item : flagged) {
            if (item == null) continue;
            int index = topSlotIndex(item.slot);
            if (index < 0) {
                // craft:/cursor:/curios: slots live outside the flat
                // inventory port — the deep-scan adapter lifts them
                // directly so a flagged stack can't hide off-grid.
                seized += seizeOffGrid(target, site, checkpoints, item);
                continue;
            }
            if (!handled.add(index)) continue;
            var stack = inv.stackAt(index);
            if (stack == null || stack.count() <= 0) continue;
            // Stale-scan guard: the flagged item id must still live at that
            // slot — either the stack itself or inside its container SNBT.
            // The SNBT fallback only applies to nested paths ("main:4>2");
            // a top-level row must match by id so a stack that merely
            // quotes the id in text is never lifted by mistake.
            String snbt = inv.snbtAt(index);
            boolean nested = item.slot != null && item.slot.contains(">");
            boolean match = item.itemId.equals(stack.id())
                    || (nested && snbt != null && snbt.contains(item.itemId));
            if (!match) continue;
            var taken = inv.extract(index, stack.count());
            if (taken == null || taken.count() <= 0) continue;
            seized += taken.count();
            var seized_ = new SeizedStack("inv/" + index, taken.id(), taken.count(),
                    snbt, List.of());
            int leftover;
            try {
                leftover = routeEvidence(site, checkpoints, seized_);
            } catch (RuntimeException ex) {
                leftover = taken.count();
            }
            if (leftover > 0) {
                dropped += leftover;
                try {
                    dropAtEvidenceOrPlayer(target, site, checkpoints, seized_, leftover);
                } catch (RuntimeException ignored) {}
            }
        }
        if (seized > 0) {
            audit.record(AuditActions.FORGERY_SEIZURE, "system", "", target.name(),
                    uuidOf(target), AuditResults.SUCCESS,
                    "site=" + (site == null ? "" : site.id)
                            + " seized=" + seized + " dropped=" + dropped);
        }
        return seized;
    }

    /**
     * Lifts a flagged stack whose slot path is outside the flat inventory —
     * crafting grid, cursor-carried stack, or a Curios slot — through the
     * deep-scan adapter, then routes it to evidence like any other seizure.
     * The same stale-scan guard applies: the lifted stack must still carry
     * the flagged id (itself or, for containers, inside its SNBT).
     */
    private int seizeOffGrid(PlayerGateway target, LawCheckpointRecord site,
                             LawCheckpointStore checkpoints,
                             com.dwurdy.straja.domain.model.SnapshotItem item) {
        var taken = ctx.deepScan().seizeAt(target.uuid(), item.slot);
        if (taken == null || taken.count() <= 0) return 0;
        if (!item.itemId.equals(taken.itemId())
                && (taken.snbt() == null || !taken.snbt().contains(item.itemId))) {
            // The stack moved between scan and seizure — return it to the
            // carrier rather than misrouting an innocent stack to evidence.
            try {
                target.giveStack(taken.itemId(), taken.count(), taken.snbt());
            } catch (RuntimeException ignored) {}
            return 0;
        }
        var seized = new SeizedStack(taken.slotPath(), taken.itemId(), taken.count(),
                taken.snbt(), taken.containedIds());
        int leftover;
        try {
            leftover = routeEvidence(site, checkpoints, seized);
        } catch (RuntimeException ex) {
            leftover = taken.count();
        }
        if (leftover > 0) {
            try {
                dropAtEvidenceOrPlayer(target, site, checkpoints, seized, leftover);
            } catch (RuntimeException ignored) {}
        }
        return taken.count();
    }

    /** Parses "main:12", "armor:2", "offhand:0" (and nested "main:4>0" → its
     * parent) into the flat inventory index, or -1 for unaddressable paths. */
    private static int topSlotIndex(String slot) {
        if (slot == null) return -1;
        String head = slot.split(">", 2)[0];
        int colon = head.indexOf(':');
        if (colon < 0) return -1;
        int n;
        try {
            n = Integer.parseInt(head.substring(colon + 1));
        } catch (NumberFormatException e) {
            return -1;
        }
        return switch (head.substring(0, colon)) {
            case "main" -> n >= 0 && n < 36 ? n : -1;
            case "armor" -> n >= 0 && n < 4 ? 36 + n : -1;
            case "offhand" -> 40;
            default -> -1;
        };
    }

    // ------------------------------------------------------------ routing

    private boolean containsContraband(SeizedStack stack, LawCheckpointRecord site,
                                       LawCheckpointStore checkpoints) {
        for (String id : stack.containedIds()) {
            if (checkpoints.isIllegal(site, id)) return true;
        }
        return false;
    }

    private static SeizedStack withCount(SeizedStack stack, int count) {
        return new SeizedStack(stack.slotPath(), stack.itemId(), count,
                stack.snbt(), stack.containedIds());
    }

    /** Sequential ordered fill across the site's evidence chain (all sites when the arrest had none). */
    private int routeEvidence(LawCheckpointRecord site, LawCheckpointStore checkpoints,
                              SeizedStack stack) {
        List<StoragePoint> evidence = evidenceChain(site, checkpoints);
        int remaining = stack.count();
        for (StoragePoint point : evidence) {
            if (remaining <= 0) break;
            int left = ctx.containers().insertStack(point.dimension(), point.x(), point.y(),
                    point.z(), stack.itemId(), remaining, stack.snbt());
            remaining = left < 0 ? remaining : left;
        }
        return remaining;
    }

    private List<StoragePoint> evidenceChain(LawCheckpointRecord site,
                                             LawCheckpointStore checkpoints) {
        if (site != null && site.evidenceChests != null && !site.evidenceChests.isEmpty()) {
            return site.evidenceChests;
        }
        List<StoragePoint> all = new ArrayList<>();
        for (var rec : checkpoints.checkpoints().values()) {
            if (rec != null && rec.evidenceChests != null) all.addAll(rec.evidenceChests);
        }
        return all;
    }

    /**
     * Personal goods always come back on release: the locker takes what fits, the
     * office keeps the rest. They never mix with evidence and never lie on the ground.
     */
    private void keepPersonal(PrisonerRegisterRecord rec, SeizedStack stack) {
        int leftover;
        try {
            leftover = routeLocker(rec, stack);
        } catch (RuntimeException brokenContainer) {
            leftover = stack.count();
        }
        if (leftover <= 0) return;
        if (rec.heldGoods == null) rec.heldGoods = new ArrayList<>();
        rec.heldGoods.add(new HeldStack(stack.itemId(), leftover, stack.snbt()));
    }

    private static int giveBack(PlayerGateway target, List<HeldStack> goods) {
        int restored = 0;
        if (goods == null) return restored;
        for (HeldStack held : goods) {
            target.giveStack(held.itemId, held.count, held.snbt);
            restored += held.count;
        }
        return restored;
    }

    /**
     * Personal-locker fill; allocates locker chests from the prison pool on
     * first use. Returns the count that did not fit.
     */
    private int routeLocker(PrisonerRegisterRecord rec, SeizedStack stack) {
        if (rec.personalLocker == null) rec.personalLocker = new ArrayList<>();
        if (rec.personalLocker.isEmpty()) allocLocker(rec);
        int remaining = stack.count();
        for (StoragePoint point : rec.personalLocker) {
            if (remaining <= 0) break;
            int left = ctx.containers().insertStack(point.dimension(), point.x(), point.y(),
                    point.z(), stack.itemId(), remaining, stack.snbt());
            remaining = left < 0 ? remaining : left;
        }
        return remaining;
    }

    /**
     * Stable sequential allocation: free pool chests (not owned by any
     * register record or pending reservation) are claimed in pool order —
     * never renumbered while in use, mirroring the prototype's pchests.
     */
    private void allocLocker(PrisonerRegisterRecord rec) {
        var data = ctx.prison().read();
        if (data.lockerPool == null || data.lockerPool.isEmpty()) return;
        var reg = ctx.prisonerRegister().read();
        Set<String> claimed = new LinkedHashSet<>();
        for (var other : reg.prisoners().values()) {
            if (other == null || other.personalLocker == null) continue;
            for (StoragePoint p : other.personalLocker) {
                if (p != null) claimed.add(p.key());
            }
        }
        for (List<String> keys : reg.pendingLockers().values()) {
            if (keys != null) claimed.addAll(keys);
        }
        int want = Math.max(1, ctx.policies().lockerChestsPerPrisoner);
        for (StoragePoint point : data.lockerPool) {
            if (point == null || rec.personalLocker.size() >= want) break;
            if (claimed.contains(point.key())) continue;
            if (!ctx.containers().isContainer(point.dimension(), point.x(), point.y(), point.z())) {
                continue; // missing/destroyed locker — skip, never claim air
            }
            rec.personalLocker.add(point);
        }
    }

    /** Overflow spill: beside the first evidence point when configured, else at the prisoner. */
    private void dropAtEvidenceOrPlayer(PlayerGateway target, LawCheckpointRecord site,
                                        LawCheckpointStore checkpoints,
                                        SeizedStack stack, int count) {
        var evidence = evidenceChain(site, checkpoints);
        if (!evidence.isEmpty()) {
            var first = evidence.get(0);
            ctx.containers().dropStack(first.dimension(), first.x(), first.y(), first.z(),
                    stack.itemId(), count, stack.snbt());
        } else {
            ctx.containers().dropStack(target.dimension(), (int) Math.floor(target.x()),
                    (int) Math.floor(target.y()), (int) Math.floor(target.z()),
                    stack.itemId(), count, stack.snbt());
        }
    }

    /** Written confiscation report (prototype cpGiveReport) — handed to the prisoner. */
    private void giveReport(PlayerGateway target, PrisonerRegisterRecord rec,
                            LawCheckpointRecord site, int contraband, int personal, int dropped) {
        List<String> pages = new ArrayList<>();
        pages.add(Tr.t("PROCES-VERBAL DE CONFISCARE\n\nDeținut: %s\nMotiv: %s%s", target.name(),
                (rec.detentionReason.isBlank() ? Tr.t("arest") : rec.detentionReason),
                (site != null ? Tr.t("\nLoc: %s", site.id) : "")));
        StringBuilder inventoryPage = new StringBuilder();
        inventoryPage.append(Tr.t("Contraband: ")).append(contraband).append(Tr.t(" obiecte\n"))
                .append(Tr.t("Bunuri personale: ")).append(personal).append(Tr.t(" obiecte\n"));
        if (dropped > 0) {
            inventoryPage.append(Tr.t("Resturi nedepozitate: ")).append(dropped);
        }
        if (!rec.confiscatedSummary.isEmpty()) {
            inventoryPage.append("\n\n").append(String.join("\n", rec.confiscatedSummary));
        }
        pages.add(inventoryPage.toString());
        pages.add(Tr.t("Bunurile personale sunt păstrate de Straja și îți sunt restituite la "
                + "eliberare. Contrabandul este reținut ca probă."));
        try {
            target.giveWrittenBook(Tr.t("Proces-verbal Straja"), "Straja", pages);
        } catch (RuntimeException ignored) {
            // A report that cannot be delivered must never undo the seizure.
        }
    }

    private static String safeGameMode(PlayerGateway p) {
        try {
            String mode = p.gameModeName();
            return mode == null || mode.isBlank() ? "survival" : mode;
        } catch (RuntimeException ex) {
            return "survival";
        }
    }

    private static String uuidOf(PlayerGateway p) {
        return p == null || p.uuid() == null ? "" : p.uuid().toString();
    }
}
