package com.dwurdy.straja.application.service;

import com.dwurdy.straja.application.StrajaContext;
import com.dwurdy.straja.application.port.out.PlayerGateway;
import com.dwurdy.straja.domain.model.BoloRecord;
import com.dwurdy.straja.domain.model.BoloStatus;
import com.dwurdy.straja.domain.model.BountyRecord;
import com.dwurdy.straja.domain.model.BountyStatus;
import com.dwurdy.straja.domain.model.BountyStore;
import com.dwurdy.straja.domain.model.Fine;
import com.dwurdy.straja.domain.model.Sentence;
import com.dwurdy.straja.domain.model.Tr;
import java.util.ArrayList;
import java.util.List;
import com.dwurdy.straja.domain.model.AuditActions;
import com.dwurdy.straja.domain.model.AuditResults;

/**
 * #231 state-issued player bounties. Inspector+ posts a price on a wanted
 * player; any player may capture them with the criminal restraint tools and
 * deliver them to a checkpoint for a full arrest. The state mints the payout
 * to the capturing hunter; the prisoner owes {@code amount * fineMultiplier}
 * as physical-coin bail — payable by anyone — or goes to the mines.
 *
 * <p>CustodyService consults this service through the {@link RestraintGate}
 * callback for the downed-or-surrendered rule, and the tether marks bounty
 * escorts via the {@code "bounty_capture"} bound-record reason.
 */
public final class BountyService {
    /** Bound-record reason marking a bounty escort (set at applyRope time). */
    public static final String BOUNTY_CAPTURE_REASON = "bounty_capture";
    /** Minimum posting rank: officer corps (Locotenent+). Comisar is above. */
    public static final int MIN_POSTER_RANK =
            com.dwurdy.straja.domain.model.Rank.LOCOTENENT.level();

    private final StrajaContext ctx;
    private final PlayerService players;
    private final AuditService audit;
    private PrisonService prison;
    /** DEBT-2: bail fines land on the debt ledger (late-bound like usePrison). */
    private DebtService debt;
    /** FUN-6: a posted bounty is an officer-band hunt call. */
    private DispatchService dispatch;

    public BountyService(StrajaContext ctx, PlayerService players, AuditService audit) {
        this.ctx = ctx;
        this.players = players;
        this.audit = audit;
    }

    public void usePrison(PrisonService prison) { this.prison = prison; }

    /** DEBT-3: bail is a pooled contribution served bounty-fine first. */
    public void useDebt(DebtService debt) { this.debt = debt; }

    public void useDispatch(DispatchService dispatch) { this.dispatch = dispatch; }

    private long now() { return ctx.clock().nowMillis(); }

    private static String uuid(PlayerGateway p) {
        return p == null || p.uuid() == null ? "" : p.uuid().toString();
    }

    private BountyStore store() {
        BountyStore store = ctx.bounties().read();
        store.ensureRecords();
        store.ensureSurrenders();
        return store;
    }

    // ------------------------------------------------------------ posting

    /**
     * Posts a bounty on a wanted player. Rank >= Inspector only. The target
     * must already carry a criminal mark — otherwise the post needs an
     * explicit reason, which auto-issues the linked BOLO. One ACTIVE bounty
     * per target.
     */
    public synchronized BountyRecord post(PlayerGateway issuer, PlayerGateway target,
                                          int amount, String reason) {
        if (issuer == null || target == null) return null;
        if (!ctx.policies().bountyEnabled) {
            issuer.refuse("straja.bounty.disabled", "straja.remedy.ask_comisar");
            return null;
        }
        var issuerState = players.state(issuer);
        if ((issuerState == null || issuerState.rank < MIN_POSTER_RANK)
                && !players.isCommissioner(issuer)) {
            issuer.refuse("straja.bounty.post_rank", "straja.remedy.inspector");
            audit.record(AuditActions.BOUNTY_POST, issuer.name(), uuid(issuer), target.name(),
                    uuid(target), AuditResults.REFUSED, "issuer_below_inspector");
            return null;
        }
        if (uuid(issuer).equals(uuid(target))) {
            issuer.refuse("straja.bounty.self_post", "straja.remedy.fix_retry");
            return null;
        }
        if (amount < ctx.policies().bountyMinAmount
                || amount > ctx.policies().bountyMaxAmount) {
            issuer.refuse("straja.bounty.amount_range", "straja.remedy.fix_retry",
                    ctx.policies().bountyMinAmount, ctx.policies().bountyMaxAmount);
            return null;
        }
        var store = store();
        if (store.activeFor(uuid(target)) != null) {
            issuer.refuse("straja.bounty.already_posted", "straja.remedy.fix_retry",
                    target.name());
            return null;
        }
        boolean wanted = isWanted(target);
        if (!wanted && (reason == null || reason.isBlank())) {
            issuer.refuse("straja.bounty.needs_reason", "straja.remedy.fix_retry");
            return null;
        }
        var record = new BountyRecord();
        record.id = store.nextBountyId();
        record.targetUuid = uuid(target);
        record.targetName = target.name();
        record.amount = amount;
        record.postedBy = issuer.name();
        record.postedByUuid = uuid(issuer);
        record.postedByRank = issuerState == null ? 0 : issuerState.rank;
        record.reason = reason == null ? "" : reason.trim();
        record.postedAt = now();
        record.expiresAt = now() + ctx.policies().bountyTtlDays * 86_400_000L;
        // A bountied player is wanted-on-sight at every arresting gate: seed
        // the authoritative BOLO directly (bypasses the on-duty issuer gate —
        // posting is an office act, not a field action).
        var boloStore = ctx.bolos().read();
        var bolo = new BoloRecord();
        bolo.id = boloStore.nextBoloId();
        bolo.subjectUuid = record.targetUuid;
        bolo.subjectName = record.targetName;
        bolo.reason = "bounty:" + record.id + (record.reason.isBlank()
                ? "" : " " + record.reason);
        bolo.issuerUuid = record.postedByUuid;
        bolo.issuerName = record.postedBy;
        bolo.issuerRank = record.postedByRank;
        bolo.createdAt = now();
        bolo.status = BoloStatus.ACTIVE;
        boloStore.records.add(bolo);
        ctx.bolos().write(boloStore);
        record.linkedBoloId = bolo.id;
        store.records.add(record);
        ctx.bounties().write(store);
        audit.record(AuditActions.BOUNTY_POST, issuer.name(), uuid(issuer), target.name(),
                uuid(target), AuditResults.SUCCESS,
                record.id + " amount=" + amount + " bolo=" + bolo.id
                        + (wanted ? "" : " auto_bolo"));
        issuer.tell(Tr.t("Recompensa %s pe numele lui %s: %s unități. Orice jucător îl poate captura.",
                record.id, target.name(), amount));
        if (dispatch != null) {
            dispatch.raise(DispatchService.SOURCE_BOUNTY, record.id,
                    Tr.t("Recompensă: %s", target.name()),
                    record.reason.isBlank() ? Tr.t("recompensă activă") : record.reason,
                    target.dimension(), target.x(), target.y(), target.z(), "",
                    record.targetUuid, record.targetName,
                    record.postedByUuid, "URGENT", "OFFICER");
        }
        return record;
    }

    /**
     * INST-3 — a state-posted bounty ("emisa de Straja") for a wanted player
     * nobody priced. No issuer exists: the record names the institution and
     * links any live BOLO on the subject. Idempotent while one is active.
     */
    public synchronized BountyRecord postSystem(String targetUuid, String targetName,
                                                int amount, String reason) {
        if (!ctx.policies().bountyEnabled || targetUuid == null
                || targetUuid.isBlank()) return null;
        var store = store();
        if (store.activeFor(targetUuid) != null) return null;
        var record = new BountyRecord();
        record.id = store.nextBountyId();
        record.targetUuid = targetUuid;
        record.targetName = targetName == null || targetName.isBlank()
                ? targetUuid : targetName;
        record.amount = Math.max(ctx.policies().bountyMinAmount,
                Math.min(amount, ctx.policies().bountyMaxAmount));
        record.postedBy = "Straja";
        record.postedByUuid = "";
        record.postedByRank = 0;
        record.reason = reason == null ? "" : reason.trim();
        record.postedAt = now();
        record.expiresAt = now() + ctx.policies().bountyTtlDays * 86_400_000L;
        // The state bounty carries its own warrant — the mark that priced it
        // may lapse on its own TTL while the hunt is still open.
        var boloStore = ctx.bolos().read();
        var bolo = new BoloRecord();
        bolo.id = boloStore.nextBoloId();
        bolo.subjectUuid = record.targetUuid;
        bolo.subjectName = record.targetName;
        bolo.reason = "bounty:" + record.id + (record.reason.isBlank()
                ? "" : " " + record.reason);
        bolo.issuerUuid = "";
        bolo.issuerName = "Straja";
        bolo.issuerRank = 0;
        bolo.createdAt = now();
        bolo.status = BoloStatus.ACTIVE;
        // expiresAt stays 0: the warrant stands until the bounty resolves.
        boloStore.records.add(bolo);
        ctx.bolos().write(boloStore);
        record.linkedBoloId = bolo.id;
        store.records.add(record);
        ctx.bounties().write(store);
        audit.record(AuditActions.BOUNTY_POST, "system", "", record.targetName,
                record.targetUuid, AuditResults.SUCCESS,
                record.id + " amount=" + record.amount + " auto_state");
        if (dispatch != null) {
            try {
                dispatch.raise(DispatchService.SOURCE_BOUNTY, record.id,
                        Tr.t("Recompensă: %s", record.targetName),
                        record.reason.isBlank() ? Tr.t("recompensă activă") : record.reason,
                        "", 0, 0, 0, "",
                        record.targetUuid, record.targetName,
                        "", "URGENT", "OFFICER");
            } catch (RuntimeException e) {
                // Dispatch is a notification layer — never drop the posting.
            }
        }
        return record;
    }

    /** Cancels an ACTIVE bounty (rank >= Inspector). The linked BOLO resolves. */
    public synchronized boolean cancel(PlayerGateway actor, String targetIdOrBountyId) {
        if (actor == null) return false;
        var actorState = players.state(actor);
        if ((actorState == null || actorState.rank < MIN_POSTER_RANK)
                && !players.isCommissioner(actor)) {
            actor.refuse("straja.bounty.post_rank", "straja.remedy.inspector");
            return false;
        }
        var store = store();
        BountyRecord record = store.find(targetIdOrBountyId);
        if (record == null || record.status != BountyStatus.ACTIVE) {
            record = store.activeFor(targetIdOrBountyId);
        }
        if (record == null) {
            actor.refuse("straja.bounty.not_found", "straja.remedy.fix_retry",
                    targetIdOrBountyId);
            return false;
        }
        record.status = BountyStatus.CANCELLED;
        ctx.bounties().write(store);
        resolveLinkedBolo(record, "bounty_cancelled");
        if (dispatch != null)
            dispatch.closeForSource(DispatchService.SOURCE_BOUNTY, record.id, "cancelled");
        audit.record(AuditActions.BOUNTY_CANCEL, actor.name(), uuid(actor), record.targetName,
                record.targetUuid, AuditResults.SUCCESS, record.id);
        actor.tell(Tr.t("Recompensa %s a fost retrasă.", record.id));
        return true;
    }

    /** Public board: every ACTIVE bounty (name, amount, remaining time). */
    public void list(PlayerGateway player) {
        if (player == null) return;
        var store = store();
        boolean any = false;
        long remainingMs;
        for (BountyRecord record : store.records) {
            if (record == null || record.status != BountyStatus.ACTIVE) continue;
            any = true;
            remainingMs = Math.max(0, record.expiresAt - now());
            player.tell(Tr.t("%s — %s: %s unități (expiră în %sh)", record.id, record.targetName,
                    record.amount, Math.max(1, remainingMs / 3_600_000L)));
        }
        if (!any) player.tellKey("straja.bounty.list_empty");
    }

    // ------------------------------------------------------------ queries

    public BountyRecord activeFor(String targetUuidOrName) {
        return store().activeFor(targetUuidOrName);
    }

    /** Every ACTIVE bounty — the read-only snapshot a desk board renders. */
    public List<BountyRecord> activeBounties() {
        var out = new ArrayList<BountyRecord>();
        for (BountyRecord record : store().records) {
            if (record != null && record.status == BountyStatus.ACTIVE) out.add(record);
        }
        return out;
    }

    public boolean isBountied(PlayerGateway target) {
        return target != null && activeFor(uuid(target)) != null;
    }

    private boolean isWanted(PlayerGateway target) {
        String id = uuid(target);
        for (BoloRecord bolo : ctx.bolos().read().records) {
            if (bolo == null || bolo.status != BoloStatus.ACTIVE) continue;
            // UUID-first identity: a bolo carrying a uuid matches by uuid
            // only; the name fallback exists for legacy uuid-less marks.
            boolean uuidBound = bolo.subjectUuid != null && !bolo.subjectUuid.isBlank();
            if ((uuidBound && id.equals(bolo.subjectUuid))
                    || (!uuidBound && target.name().equalsIgnoreCase(bolo.subjectName))) {
                return true;
            }
        }
        var rec = ctx.prisonerRegister().read().prisoner(id);
        return rec != null
                && rec.status == com.dwurdy.straja.domain.model.PrisonerStatus.FUGITIVE;
    }

    // ------------------------------------------------------------ surrender

    /**
     * {@code /straja surrender}: a bountied target within surrenderRadius of
     * any other online player flags voluntary capture — the next restraint
     * application (rope/sack) succeeds without the downed requirement.
     */
    public synchronized boolean surrender(PlayerGateway target) {
        if (target == null) return false;
        var record = activeFor(uuid(target));
        if (record == null) {
            target.refuse("straja.bounty.not_hunted", "straja.remedy.retry");
            return false;
        }
        double radius = ctx.policies().bountySurrenderRadius;
        PlayerGateway captor = null;
        for (var p : ctx.server().onlinePlayers()) {
            if (p == null || uuid(p).equals(uuid(target))
                    || !p.dimension().equals(target.dimension())) continue;
            double dx = p.x() - target.x(), dy = p.y() - target.y(),
                    dz = p.z() - target.z();
            if (dx * dx + dy * dy + dz * dz <= radius * radius) {
                captor = p;
                break;
            }
        }
        if (captor == null) {
            target.refuse("straja.bounty.surrender_alone", "straja.remedy.retry");
            return false;
        }
        var store = store();
        store.surrenders.put(uuid(target),
                now() + ctx.policies().bountySurrenderSeconds * 1000L);
        ctx.bounties().write(store);
        target.tell(Tr.t("Te-ai predat. %s te poate lega și preda.", captor.name()));
        captor.tell(Tr.t("%s s-a predat. Îl poți lega cu Frânghia.", target.name()));
        audit.record(AuditActions.BOUNTY_SURRENDER, captor.name(), uuid(captor),
                target.name(), uuid(target), AuditResults.SUCCESS, record.id);
        return true;
    }

    /** Valid (unexpired) surrender flag for a target uuid. */
    public boolean hasSurrenderFlag(String targetUuid) {
        Long until = store().surrenders.get(targetUuid);
        return until != null && now() <= until;
    }

    /** Consumes the surrender flag after a successful restraint application. */
    public void consumeSurrender(String targetUuid) {
        var store = store();
        if (store.surrenders.remove(targetUuid) != null) ctx.bounties().write(store);
    }

    // ------------------------------------------------- restraint gate SPI

    /**
     * Bounty-scoped gate consulted by CustodyService before a civilian applies
     * rope/sack to a bountied target. Returns null when the restraint is
     * allowed (target is downed or surrendered); a refusal reason key when not.
     */
    public String restraintRefusal(PlayerGateway issuer, PlayerGateway target,
                                   boolean downed) {
        var record = target == null ? null : activeFor(uuid(target));
        if (record == null) return null; // not bountied — freeform rules apply
        if (downed || hasSurrenderFlag(uuid(target))) return null;
        if (issuer != null) {
            issuer.refuse("straja.bounty.restraint_fight", "straja.remedy.downed_or_surrender",
                    target.name());
        }
        return "bounty_target_not_subdued";
    }

    // --------------------------------------------------- capture -> money

    /**
     * Arrest hook (wired via {@code prison.onArrest}): a successfully arrested
     * bounty target completes the contract — payout to the delivering hunter
     * (bounty-escort issuer, else the arresting actor), the linked BOLO
     * resolves through the normal release path, and a 2x bail fine lands on
     * the prisoner.
     */
    public synchronized void onArrested(Sentence sentence) {
        if (sentence == null || !ctx.policies().bountyEnabled) return;
        var store = store();
        var record = store.activeFor(sentence.targetUuid);
        if (record == null) return;
        record.status = BountyStatus.CAPTURED;
        record.capturedAt = now();
        record.bailDeadlineAt = now() + ctx.policies().bountyBailWindowHours * 3_600_000L;
        // Hunter: the civilian who bound the captive for bounty, else the
        // arresting actor (an officer who catches a bounty earns it too).
        var bound = ctx.custody().read().bound.get(sentence.targetUuid);
        if (bound != null && BOUNTY_CAPTURE_REASON.equals(bound.reason)
                && bound.issuerUuid != null && !bound.issuerUuid.isBlank()) {
            record.hunterUuid = bound.issuerUuid;
            record.hunterName = bound.issuer;
        } else if (sentence.arrestedByUuid != null && !sentence.arrestedByUuid.isBlank()
                && !sentence.arrestedByUuid.equals(record.postedByUuid)) {
            record.hunterUuid = sentence.arrestedByUuid;
            record.hunterName = sentence.arrestedBy;
        }
        // Bail fine: 2x bounty, issued in-sentence so it escalates only if it
        // survives the sentence unpaid.
        var fineData = ctx.fines().read();
        var fine = new Fine();
        fine.id = fineData.nextFineId();
        fine.target = sentence.target;
        fine.targetUuid = sentence.targetUuid;
        fine.issuer = "Straja";
        fine.issuerUuid = "";
        fine.law = "bounty_capture";
        fine.description = Tr.t("Cautionare recompensă %s (2× recompensa de %s)", record.id, record.amount);
        fine.amount = (int) Math.round(record.amount * ctx.policies().bountyFineMultiplier);
        fine.status = "IN_SENTENCE";
        fine.issuedAt = now();
        fine.sentenceId = sentence.id;
        fineData.fines.add(fine);
        ctx.fines().write(fineData);
        record.linkedFineId = fine.id;
        // DEBT-2: a bail fine set on an in-custody prisoner levies custody
        // coins. (Fresh bookings show no custody record yet — the levy is
        // deliberately not part of booking.)
        if (debt != null && ctx.policies().debtEnabled) {
            var rec = ctx.prisonerRegister().read().prisoner(fine.targetUuid);
            if (rec != null && !rec.status.isReleased()) debt.levy(fine.targetUuid);
        }
        payout(record);
        ctx.bounties().write(store);
        audit.record(AuditActions.BOUNTY_CAPTURE, record.hunterName, record.hunterUuid,
                sentence.target, sentence.targetUuid, AuditResults.SUCCESS,
                record.id + " payout=" + record.amount + " fine=" + fine.id
                        + "@" + fine.amount);
        if (dispatch != null)
            dispatch.closeForSource(DispatchService.SOURCE_BOUNTY, record.id, "captured");
    }

    private void payout(BountyRecord record) {
        if (record.hunterUuid == null || record.hunterUuid.isBlank()) return;
        var hunter = ctx.server().findPlayer(record.hunterUuid);
        if (hunter == null) {
            record.payoutPending = true;
            return;
        }
        var deposit = ctx.currency().deposit(hunter, record.amount,
                "bounty:" + record.id);
        if (deposit.ok()) {
            hunter.tell(Tr.t("Recompensa %s plătită: %s unități pentru capturarea lui %s.", record.id,
                    record.amount, record.targetName));
        } else {
            // Coin provider unavailable or inventory full — retry on login.
            record.payoutPending = true;
        }
    }

    /** Pending-payout delivery on login (hunter was offline at capture). */
    public synchronized void recoverOnLogin(PlayerGateway player) {
        if (player == null) return;
        var store = store();
        boolean changed = false;
        for (BountyRecord record : store.records) {
            if (record == null || !record.payoutPending
                    || !uuid(player).equals(record.hunterUuid)) continue;
            var deposit = ctx.currency().deposit(player, record.amount,
                    "bounty:" + record.id);
            if (deposit.ok()) {
                record.payoutPending = false;
                changed = true;
                player.tell(Tr.t("Recompensa %s plătită: %s unități pentru capturarea lui %s.", record.id,
                        record.amount, record.targetName));
            }
        }
        if (changed) ctx.bounties().write(store);
    }

    // ------------------------------------------------------------- bail

    /**
     * Third-party bail: {@code payer} covers the bounty-capture fine of
     * {@code targetName} in physical coins — paid bail releases the prisoner
     * immediately. Anyone may pay for anyone.
     */
    public synchronized boolean payBail(PlayerGateway payer, String targetName) {
        return payBail(payer, targetName, null);
    }

    /**
     * DEBT-3 (#236): bail is a pooled contribution — it lands on the
     * bounty-capture fine(s) first, then the rest of the prisoner's debt
     * oldest-first. An omitted amount covers the full remainder; a covered
     * bounty fine still ends the sentence BAIL_PAID.
     */
    public synchronized boolean payBail(PlayerGateway payer, String targetName,
                                        Integer amount) {
        if (payer == null || debt == null) return false;
        String targetUuid = debt.resolveDebtorUuid(targetName);
        var applied = debt.payContribution(payer, targetUuid, amount,
                "BAIL", "bounty_capture");
        if (applied.isEmpty()) return false;
        int paid = applied.stream().mapToInt(DebtService.Allocation::applied).sum();
        String display = targetName;
        boolean bountyFine = false, open = false;
        for (Fine f : ctx.fines().read().fines) {
            if (f == null || !"bounty_capture".equals(f.law)
                    || !targetUuid.equals(f.targetUuid)) continue;
            bountyFine = true;
            display = f.target;
            if (DebtService.PAYABLE.contains(f.status) && f.remaining() > 0) {
                open = true;
            }
        }
        boolean covered = bountyFine && !open;
        audit.record(AuditActions.BOUNTY_BAIL, payer.name(), uuid(payer), display,
                targetUuid, AuditResults.SUCCESS, "amount=" + paid + " covered=" + covered
                        + " thirdParty=" + !uuid(payer).equals(targetUuid));
        // Paid bail releases immediately — the sentence ends BAIL_PAID.
        if (covered) {
            payer.tell(Tr.t("Cauțiunea lui %s a fost plătită (%s unități). Eliberarea se procesează.",
                    display, paid));
            if (prison != null) prison.releaseForBail(targetUuid);
        }
        return true;
    }

    // ------------------------------------------------------------- tick

    /** Periodic sweep: TTL expiry + lapsed surrender flags + bail-window
     *  camp transfers. Wired into the server tick; self-gates to once a
     *  second — expiry granularity does not need per-tick store reads. */
    public synchronized void tick() {
        if (ctx.server().tickCount() % 20 != 0) return;
        var store = store();
        boolean changed = false;
        var it = store.surrenders.entrySet().iterator();
        while (it.hasNext()) {
            if (now() > it.next().getValue()) {
                it.remove();
                changed = true;
            }
        }
        for (BountyRecord record : store.records) {
            if (record == null || record.status != BountyStatus.ACTIVE) continue;
            if (now() >= record.expiresAt) {
                record.status = BountyStatus.EXPIRED;
                changed = true;
                resolveLinkedBolo(record, "bounty_expired");
                if (dispatch != null)
                    dispatch.closeForSource(DispatchService.SOURCE_BOUNTY, record.id, "bounty_expired");
                audit.record(AuditActions.BOUNTY_EXPIRE, "system", "", record.targetName,
                        record.targetUuid, AuditResults.SUCCESS, record.id);
            }
        }
        // Bail window lapsed, fine still unpaid -> send to the mines.
        for (BountyRecord record : store.records) {
            if (record == null || record.status != BountyStatus.CAPTURED
                    || record.campTransferAttempted || record.bailDeadlineAt == 0
                    || now() < record.bailDeadlineAt) continue;
            var fine = ctx.fines().read().find(record.linkedFineId);
            if (fine != null && "PAID".equals(fine.status)) {
                record.campTransferAttempted = true;
                changed = true;
                continue;
            }
            if (prison != null) {
                String campId = ctx.policies().bountyDefaultCampId;
                if (campId == null || campId.isBlank()) {
                    var camps = ctx.laborCamps().read().camps();
                    campId = camps.isEmpty() ? "" : camps.keySet().iterator().next();
                }
                // Only mark attempted when a camp actually exists — an
                // unconfigured server retries after one is created.
                if (!campId.isBlank()) {
                    record.campTransferAttempted = true;
                    changed = true;
                    prison.systemTransferToCamp(record.targetUuid, campId);
                }
            }
        }
        if (changed) ctx.bounties().write(store);
    }

    private void resolveLinkedBolo(BountyRecord record, String reason) {
        if (record.linkedBoloId == null || record.linkedBoloId.isBlank()) return;
        var boloStore = ctx.bolos().read();
        var bolo = boloStore.find(record.linkedBoloId);
        if (bolo != null && bolo.status == BoloStatus.ACTIVE) {
            bolo.status = BoloStatus.RESOLVED;
            ctx.bolos().write(boloStore);
        }
    }
}
