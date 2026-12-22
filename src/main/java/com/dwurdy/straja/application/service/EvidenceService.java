package com.dwurdy.straja.application.service;

import com.dwurdy.straja.application.StrajaContext;
import com.dwurdy.straja.application.port.in.RoleplayExpansionUseCase;
import com.dwurdy.straja.application.port.out.InventoryView;
import com.dwurdy.straja.application.port.out.ItemView;
import com.dwurdy.straja.application.port.out.PlayerGateway;
import com.dwurdy.straja.domain.model.Capability;
import com.dwurdy.straja.domain.model.CustodyState;
import com.dwurdy.straja.domain.model.CustodyStatus;
import com.dwurdy.straja.domain.model.EvidenceCustodyEvent;
import com.dwurdy.straja.domain.model.EvidenceRecord;
import com.dwurdy.straja.domain.model.EvidenceStatus;
import com.dwurdy.straja.domain.model.EvidenceStore;
import com.dwurdy.straja.domain.model.ItemSpec;
import com.dwurdy.straja.domain.model.PlayerCondition;
import com.dwurdy.straja.domain.model.RestraintStatus;
import com.dwurdy.straja.domain.model.ArrestRecord;
import com.dwurdy.straja.domain.model.Tr;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import com.dwurdy.straja.domain.model.AuditActions;
import com.dwurdy.straja.domain.model.AuditResults;

/** Server-side search snapshots, one-stack confiscation, and custody history. */
public final class EvidenceService {
    private static final long SEARCH_SESSION_TTL_MS = 60_000L;
    private final StrajaContext ctx;
    private final PlayerService players;
    private final AuditService audit;
    private final Map<String, SearchSession> sessions = new LinkedHashMap<>();

    public EvidenceService(StrajaContext ctx, PlayerService players, AuditService audit) {
        this.ctx = ctx;
        this.players = players;
        this.audit = audit;
    }

    private long now() { return ctx.clock().nowMillis(); }

    private EvidenceStore store() {
        EvidenceStore store = ctx.evidence().read();
        store.ensureRecords();
        store.ensurePendingDeliveries();
        for (EvidenceRecord record : store.records.values()) {
            if (record == null) continue;
            if (record.itemData == null) record.itemData = new LinkedHashMap<>();
            if (record.custodyHistory == null) record.custodyHistory = new ArrayList<>();
        }
        return store;
    }

    public synchronized void purgeExpiredSessions() {
        sessions.entrySet().removeIf(entry -> entry.getValue() == null
                || entry.getValue().expiresAt() < now());
    }

    public synchronized RoleplayExpansionUseCase.SearchView beginSearch(
            PlayerGateway guard, PlayerGateway target) {
        purgeExpiredSessions();
        SearchDenial failure = eligibilityFailure(guard, target);
        if (failure != null) {
            guard.refuse(failure.key(), failure.remedy());
            audit.record(AuditActions.SEARCH_STARTED, guard.name(), uuid(guard),
                    target != null ? target.name() : "", target != null ? uuid(target) : "",
                    AuditResults.REFUSED, failure.key());
            return null;
        }
        String token = ctx.ids().token();
        List<RoleplayExpansionUseCase.SearchSlot> slots = new ArrayList<>();
        InventoryView inventory = target.inventory();
        for (int slot = 0; slot < inventory.slots(); slot++) {
            ItemView item = inventory.stackAt(slot);
            if (!item.isEmpty()) slots.add(new RoleplayExpansionUseCase.SearchSlot(slot, item));
        }
        sessions.put(token, new SearchSession(guard.uuid(), target.uuid(),
                guard.dimension(), target.dimension(), now(), slots));
        audit.record(AuditActions.SEARCH_STARTED, guard.name(), uuid(guard),
                target.name(), uuid(target), AuditResults.SUCCESS, "read_only_snapshot");
        guard.tell(Tr.t("Search opened for %s. The inventory is read-only.", target.name()));
        return new RoleplayExpansionUseCase.SearchView(token, target.name(), List.copyOf(slots));
    }

    public synchronized boolean confiscate(PlayerGateway guard, String token, int slot,
                                           int amount, String reason, String incidentId) {
        SearchSession session = sessions.remove(token);
        if (session == null || !session.guardUuid.equals(guard == null ? null : guard.uuid())
                || session.expiresAt() < now()) {
            if (guard != null) guard.refuse("straja.evidence.search_stale", "straja.remedy.retry");
            return false;
        }
        PlayerGateway target = ctx.server().findPlayer(session.targetUuid);
        if (target == null || eligibilityFailure(guard, target) != null) {
            if (guard != null) guard.refuse("straja.evidence.search_moved", "straja.remedy.retry");
            audit.record(AuditActions.ITEM_CONFISCATED, name(guard), uuid(guard),
                    session.targetUuid.toString(), "", AuditResults.REFUSED, "context_changed");
            return false;
        }
        RoleplayExpansionUseCase.SearchSlot selected = session.slot(slot);
        if (selected == null || amount != selected.item().count() || amount <= 0) {
            guard.refuse("straja.evidence.stack_changed", "straja.remedy.retry");
            return false;
        }
        ItemView current = target.inventory().stackAt(slot);
        if (!sameStack(selected.item(), current)) {
            guard.refuse("straja.evidence.item_changed", "straja.remedy.retry");
            audit.record(AuditActions.ITEM_CONFISCATED, guard.name(), uuid(guard),
                    target.name(), uuid(target), AuditResults.REFUSED, "stale_slot");
            return false;
        }
        EvidenceStore data = store();
        String previewId = data.nextEvidenceIdPreview();
        ItemSpec previewBag = evidenceBag(previewId);
        ItemSpec previewReceipt = confiscationReceipt(previewId);
        if (!guard.inventory().canReceive(List.of(previewBag))) {
            guard.refuse("straja.evidence.bag_full", "straja.remedy.retry");
            audit.record(AuditActions.ITEM_CONFISCATED, guard.name(), uuid(guard),
                    target.name(), uuid(target), AuditResults.REFUSED, "guard_inventory_full");
            return false;
        }
        if (!target.inventory().canReceive(List.of(previewReceipt))) {
            guard.refuse("straja.evidence.target_full", "straja.remedy.retry");
            audit.record(AuditActions.ITEM_CONFISCATED, guard.name(), uuid(guard),
                    target.name(), uuid(target), AuditResults.REFUSED, "target_inventory_full");
            return false;
        }
        ItemView taken = target.inventory().extract(slot, amount);
        if (!sameStack(selected.item(), taken)) {
            guard.refuse("straja.evidence.take_fail", "straja.remedy.retry");
            return false;
        }
        EvidenceRecord evidence = new EvidenceRecord();
        evidence.id = data.nextEvidenceId();
        evidence.sourcePlayerUuid = uuid(target);
        evidence.sourcePlayerName = target.name();
        evidence.seizingGuardUuid = uuid(guard);
        evidence.seizingGuardName = guard.name();
        evidence.itemId = taken.id();
        evidence.itemName = taken.id();
        evidence.amount = taken.count();
        evidence.maxStackSize = taken.maxStackSize();
        evidence.itemData = new LinkedHashMap<>(taken.customData());
        evidence.seizedAt = now();
        evidence.reason = clean(reason, ctx.policies().evidenceMaxReasonLength);
        evidence.incidentId = cleanId(incidentId);
        evidence.status = EvidenceStatus.IN_GUARD_CUSTODY;
        evidence.currentCustodianUuid = uuid(guard);
        evidence.currentCustodianName = guard.name();
        evidence.currentLocation = guard.dimension();
        move(evidence, null, EvidenceStatus.IN_GUARD_CUSTODY, "", uuid(guard),
                guard, "confiscated");
        data.records.put(evidence.id, evidence);
        ctx.evidence().write(data);
        linkCase(evidence);

        ItemSpec bag = evidenceBag(evidence.id);
        ItemSpec receipt = confiscationReceipt(evidence.id);
        boolean bagDelivered = guard.giveVerified(bag);
        boolean receiptDelivered = target.giveVerified(receipt);
        if (!bagDelivered || !receiptDelivered) {
            EvidenceStore.PendingDelivery pending = new EvidenceStore.PendingDelivery();
            pending.evidenceId = evidence.id;
            pending.guardUuid = uuid(guard);
            pending.targetUuid = uuid(target);
            pending.bagDelivered = bagDelivered;
            pending.receiptDelivered = receiptDelivered;
            pending.createdAt = now();
            data.pendingDeliveries.put(evidence.id, pending);
            ctx.evidence().write(data);
        }
        String msg = Tr.t("Confiscated: %s x%s | evidence %s | guard %s", taken.id(), taken.count(), evidence.id,
                guard.name());
        target.tell(msg);
        guard.tell(msg);
        if (!bagDelivered || !receiptDelivered) {
            guard.refuse("straja.evidence.doc_deferred", "straja.remedy.wait");
            target.tell(Tr.t("The physical receipt will be retried when you reconnect."));
        }
        audit.record(AuditActions.ITEM_CONFISCATED, guard.name(), uuid(guard),
                target.name(), uuid(target),
                bagDelivered && receiptDelivered ? AuditResults.SUCCESS : AuditResults.SUCCESS_PENDING_DELIVERY, evidence.id);
        return true;
    }

    /** Retries only the reference item owed to the player who just connected. */
    public synchronized void deliverPending(PlayerGateway player) {
        if (player == null || player.uuid() == null) return;
        EvidenceStore data = store();
        boolean changed = false;
        for (EvidenceStore.PendingDelivery pending
                : new ArrayList<>(data.pendingDeliveries.values())) {
            if (pending == null || (!uuid(player).equals(pending.guardUuid)
                    && !uuid(player).equals(pending.targetUuid))) continue;
            EvidenceRecord evidence = data.records.get(pending.evidenceId);
            if (evidence == null) continue;
            if (uuid(player).equals(pending.guardUuid) && !pending.bagDelivered
                    && player.giveVerified(evidenceBag(evidence.id))) {
                pending.bagDelivered = true;
                changed = true;
            }
            if (uuid(player).equals(pending.targetUuid) && !pending.receiptDelivered
                    && player.giveVerified(confiscationReceipt(evidence.id))) {
                pending.receiptDelivered = true;
                changed = true;
            }
            if (pending.bagDelivered && pending.receiptDelivered) {
                data.pendingDeliveries.remove(pending.evidenceId);
                changed = true;
                player.tell(Tr.t("The physical documents for evidence %s were delivered.", pending.evidenceId));
            }
        }
        if (changed) ctx.evidence().write(data);
    }

    public synchronized boolean deposit(PlayerGateway actor, String evidenceId) {
        EvidenceStore data = store();
        EvidenceRecord evidence = data.records.get(evidenceId);
        if (evidence == null || evidence.status != EvidenceStatus.IN_GUARD_CUSTODY) {
            if (actor != null) actor.refuse("straja.evidence.not_in_custody", "straja.remedy.archivist");
            return false;
        }
        if (!authorizedArchive(actor)) {
            actor.refuse("straja.evidence.deposit_rank", "straja.remedy.archivist");
            return false;
        }
        move(evidence, evidence.status, EvidenceStatus.DEPOSITED,
                evidence.currentCustodianUuid, "archive", actor, "archivist_deposit");
        evidence.currentCustodianName = actor.name();
        evidence.currentLocation = "archive";
        ctx.evidence().write(data);
        audit.record(AuditActions.EVIDENCE_DEPOSIT, actor.name(), uuid(actor),
                evidence.id, evidence.sourcePlayerUuid, AuditResults.SUCCESS, "");
        actor.tell(Tr.t("Evidence %s was submitted to the Archive.", evidence.id));
        return true;
    }

    public synchronized boolean returnToOwner(PlayerGateway actor, String evidenceId) {
        EvidenceStore data = store();
        EvidenceRecord evidence = data.records.get(evidenceId);
        if (evidence == null || evidence.status == EvidenceStatus.RETURNED
                || evidence.status == EvidenceStatus.DESTROYED) {
            if (actor != null) actor.refuse("straja.evidence.no_return", "straja.remedy.archivist");
            return false;
        }
        if (!authorizedArchive(actor)) {
            actor.refuse("straja.evidence.return_rank", "straja.remedy.archivist");
            return false;
        }
        PlayerGateway owner = ctx.server().findPlayer(evidence.sourcePlayerUuid);
        if (owner == null || !owner.isOnline()) {
            actor.refuse("straja.evidence.owner_offline", "straja.remedy.wait");
            return false;
        }
        ItemSpec original = new ItemSpec(evidence.itemId, evidence.amount,
                Map.copyOf(evidence.itemData), null);
        if (!owner.giveVerified(original)) {
            actor.refuse("straja.evidence.owner_full", "straja.remedy.wait");
            return false;
        }
        move(evidence, evidence.status, EvidenceStatus.RETURNED,
                evidence.currentCustodianUuid, uuid(owner), actor, "returned_to_owner");
        evidence.currentCustodianName = owner.name();
        evidence.currentLocation = "player";
        ctx.evidence().write(data);
        audit.record(AuditActions.EVIDENCE_RETURN, actor.name(), uuid(actor),
                evidence.id, owner.name(), AuditResults.SUCCESS, "");
        return true;
    }

    public synchronized boolean transfer(PlayerGateway actor, String evidenceId,
                                         PlayerGateway recipient, String reason) {
        EvidenceStore data = store();
        EvidenceRecord evidence = data.records.get(evidenceId);
        if (evidence == null || evidence.status == EvidenceStatus.RETURNED
                || evidence.status == EvidenceStatus.DESTROYED) {
            if (actor != null) actor.refuse("straja.evidence.no_transfer", "straja.remedy.archivist");
            return false;
        }
        if (!authorizedArchive(actor) || !authorizedCustodian(recipient)) {
            if (actor != null) actor.refuse("straja.evidence.transfer_auth", "straja.remedy.ask_commissioner");
            return false;
        }
        EvidenceStatus next = players.isOnDutyGuard(recipient)
                ? EvidenceStatus.IN_GUARD_CUSTODY : EvidenceStatus.DEPOSITED;
        String safeReason = clean(reason, ctx.policies().evidenceMaxReasonLength);
        move(evidence, evidence.status, next, evidence.currentCustodianUuid,
                uuid(recipient), actor, safeReason);
        evidence.currentCustodianUuid = uuid(recipient);
        evidence.currentCustodianName = recipient.name();
        evidence.currentLocation = players.isOnDutyGuard(recipient) ? recipient.dimension() : "archive";
        ctx.evidence().write(data);
        audit.record(AuditActions.EVIDENCE_TRANSFER, actor.name(), uuid(actor), evidence.id,
                uuid(recipient), AuditResults.SUCCESS, safeReason);
        actor.tell(Tr.t("Evidence %s was transferred to %s.", evidence.id, recipient.name()));
        return true;
    }

    public synchronized boolean destroy(PlayerGateway actor, String evidenceId, String reason) {
        EvidenceStore data = store();
        EvidenceRecord evidence = data.records.get(evidenceId);
        if (evidence == null || evidence.status == EvidenceStatus.RETURNED
                || evidence.status == EvidenceStatus.DESTROYED) {
            if (actor != null) actor.refuse("straja.evidence.no_destroy", "straja.remedy.ask_commissioner");
            return false;
        }
        if (actor == null || !players.isCommissioner(actor)) {
            if (actor != null) actor.refuse("straja.evidence.destroy_rank", "straja.remedy.ask_commissioner");
            return false;
        }
        String safeReason = clean(reason, ctx.policies().evidenceMaxReasonLength);
        move(evidence, evidence.status, EvidenceStatus.DESTROYED,
                evidence.currentCustodianUuid, "", actor,
                safeReason);
        evidence.currentCustodianUuid = "";
        evidence.currentCustodianName = "";
        evidence.currentLocation = "destroyed";
        ctx.evidence().write(data);
        audit.record(AuditActions.EVIDENCE_DESTROY, actor.name(), uuid(actor), evidence.id,
                evidence.sourcePlayerUuid, AuditResults.SUCCESS, safeReason);
        actor.tell(Tr.t("Evidence %s was marked as destroyed.", evidence.id));
        return true;
    }

    public synchronized List<EvidenceRecord> recordsForCase(PlayerGateway viewer, String caseId) {
        if (!authorizedArchive(viewer)) return List.of();
        String safe = cleanId(caseId);
        return store().records.values().stream()
                .filter(e -> e != null && safe.equals(e.caseId))
                .toList();
    }

    public synchronized List<EvidenceRecord> recordsFor(PlayerGateway viewer) {
        if (!authorizedArchive(viewer)) return List.of();
        return List.copyOf(store().records.values().stream().filter(java.util.Objects::nonNull).toList());
    }

    public synchronized EvidenceRecord find(String evidenceId) {
        return store().records.get(evidenceId);
    }

    public boolean canSearch(PlayerGateway guard, PlayerGateway target) {
        return eligibleGuard(guard) && target != null && eligibilityFailure(guard, target) == null;
    }

    private boolean eligibleGuard(PlayerGateway guard) {
        return guard != null && ctx.policies().evidenceEnabled
                && players.isOnDutyGuard(guard)
                && (players.isCommissioner(guard)
                    || players.hasCapability(guard, Capability.USE_CUFFS))
                && guard.health() > 0;
    }

    private record SearchDenial(String key, String remedy) {}

    private SearchDenial eligibilityFailure(PlayerGateway guard, PlayerGateway target) {
        if (!eligibleGuard(guard)) return new SearchDenial("straja.evidence.search_guard", "straja.remedy.duty");
        if (target == null || !target.isOnline()) return new SearchDenial("straja.evidence.target_unavailable", "straja.remedy.retry");
        if (!guard.dimension().equals(target.dimension())) return new SearchDenial("straja.evidence.other_dimension", "straja.remedy.retry");
        double dx = guard.x() - target.x();
        double dy = guard.y() - target.y();
        double dz = guard.z() - target.z();
        double range = ctx.policies().searchRangeBlocks;
        if (dx * dx + dy * dy + dz * dz > range * range) return new SearchDenial("straja.evidence.too_far", "straja.remedy.retry");
        CustodyState state = ctx.custody().read().states.get(uuid(target));
        if (state == null || !searchable(state)) {
            return new SearchDenial("straja.evidence.no_context", "straja.remedy.retry");
        }
        return null;
    }

    private static boolean searchable(CustodyState state) {
        return state.restraint == RestraintStatus.CUFFED
                || state.custody == CustodyStatus.ARRESTED
                || state.custody == CustodyStatus.JAILED
                || state.condition == PlayerCondition.DOWNED
                || state.condition == PlayerCondition.UNCONSCIOUS_CUSTODY;
    }

    private boolean authorizedArchive(PlayerGateway actor) {
        if (actor == null) return false;
        if (players.isCommissioner(actor)) return true;
        var archive = ctx.archive().read();
        return archive.archivists != null && archive.archivists.containsKey(uuid(actor));
    }

    private boolean authorizedCustodian(PlayerGateway actor) {
        if (actor == null || !actor.isOnline()) return false;
        if (players.isCommissioner(actor) || players.isOnDutyGuard(actor)) return true;
        var archive = ctx.archive().read();
        return archive.archivists != null && archive.archivists.containsKey(uuid(actor));
    }

    private void move(EvidenceRecord evidence, EvidenceStatus previous,
                      EvidenceStatus next, String previousCustodian,
                      String newCustodian, PlayerGateway actor, String reason) {
        EvidenceCustodyEvent event = new EvidenceCustodyEvent();
        event.at = now();
        event.evidenceId = evidence.id;
        event.previousStatus = previous;
        event.newStatus = next;
        event.previousCustodianUuid = previousCustodian == null ? "" : previousCustodian;
        event.newCustodianUuid = newCustodian == null ? "" : newCustodian;
        event.actorUuid = uuid(actor);
        event.actorName = name(actor);
        event.reason = reason;
        evidence.custodyHistory.add(event);
    }

    private static boolean sameStack(ItemView left, ItemView right) {
        return left != null && right != null && !left.isEmpty() && !right.isEmpty()
                && left.id().equals(right.id()) && left.count() == right.count()
                && java.util.Objects.equals(left.customData(), right.customData());
    }

    private static ItemSpec evidenceBag(String evidenceId) {
        return ItemSpec.of("straja:evidence_bag", 1)
                .named(Tr.t("Evidence bag %s", evidenceId))
                .withData("EvidenceId", evidenceId);
    }

    private static ItemSpec confiscationReceipt(String evidenceId) {
        return ItemSpec.of("straja:confiscation_receipt", 1)
                .named(Tr.t("Confiscation receipt %s", evidenceId))
                .withData("EvidenceId", evidenceId);
    }

    /** Links a newly seized item into the existing formal case when one exists. */
    private void linkCase(EvidenceRecord evidence) {
        var data = ctx.arrestRecords().read();
        ArrestRecord candidate = null;
        for (ArrestRecord record : data.ensureRecords()) {
            if (record == null || !evidence.sourcePlayerUuid.equals(record.detaineeUuid)) continue;
            if (!evidence.incidentId.isBlank() && evidence.incidentId.equals(record.incidentId)) {
                candidate = record;
                break;
            }
            if (candidate == null
                    && record.status != com.dwurdy.straja.domain.model.ArrestRecordStatus.FINALIZED) {
                candidate = record;
            }
        }
        if (candidate == null) return;
        evidence.caseId = candidate.id;
        if (candidate.evidenceIds == null) candidate.evidenceIds = new ArrayList<>();
        if (!candidate.evidenceIds.contains(evidence.id)) candidate.evidenceIds.add(evidence.id);
        ctx.arrestRecords().write(data);

        // The evidence record was persisted before this link was discovered.
        // Persist the updated caseId as well, otherwise the case and evidence
        // stores disagree after the next read (and after a server restart).
        var evidenceData = ctx.evidence().read();
        var persistedEvidence = evidenceData.records == null ? null
                : evidenceData.records.get(evidence.id);
        if (persistedEvidence != null) {
            persistedEvidence.caseId = candidate.id;
            ctx.evidence().write(evidenceData);
        }
    }

    private static String uuid(PlayerGateway player) {
        return player == null || player.uuid() == null ? "" : player.uuid().toString();
    }

    private static String name(PlayerGateway player) {
        return player == null ? "" : player.name();
    }

    private static String clean(String value, int max) {
        if (value == null) return "";
        String clean = value.trim().replaceAll("\\p{Cntrl}", " ");
        return clean.length() > max ? clean.substring(0, max) : clean;
    }

    private static String cleanId(String value) {
        if (value == null) return "";
        String clean = value.trim();
        return clean.matches("[A-Za-z0-9_-]{1,80}") ? clean : "";
    }

    private record SearchSession(UUID guardUuid, UUID targetUuid,
                                 String guardDimension, String targetDimension,
                                 long createdAt,
                                 List<RoleplayExpansionUseCase.SearchSlot> slots) {
        long expiresAt() { return createdAt + SEARCH_SESSION_TTL_MS; }
        RoleplayExpansionUseCase.SearchSlot slot(int index) {
            return slots.stream().filter(s -> s.slot() == index).findFirst().orElse(null);
        }
    }
}
