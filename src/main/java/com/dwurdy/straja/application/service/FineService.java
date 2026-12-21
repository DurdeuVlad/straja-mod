package com.dwurdy.straja.application.service;

import com.dwurdy.straja.application.StrajaContext;
import com.dwurdy.straja.application.port.in.FineRoleplayUseCase;
import com.dwurdy.straja.application.port.in.PrisonRoleplayUseCase;
import com.dwurdy.straja.application.port.out.PlayerGateway;
import com.dwurdy.straja.domain.model.Capability;
import com.dwurdy.straja.domain.model.Fine;
import com.dwurdy.straja.domain.model.FineStore;
import com.dwurdy.straja.domain.model.FineTask;
import com.dwurdy.straja.domain.model.GuardState;
import com.dwurdy.straja.domain.model.ItemSpec;
import com.dwurdy.straja.domain.model.SetupData;
import com.dwurdy.straja.domain.model.StrajaPolicies;

import com.dwurdy.straja.domain.model.Tr;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import com.dwurdy.straja.domain.model.AuditActions;
import com.dwurdy.straja.domain.model.AuditResults;

/**
 * Fines, appeals, escalation, recovery tasks, hearing warrants and jailer
 * assault missions. Faithful port of the KubeJS FineService semantics.
 */
public class FineService implements FineRoleplayUseCase {
    private static final long TICK_MS = 1000;
    private static final long PERSIST_MS = 5000;
    private static final long DAY_MS = 24L * 60 * 60 * 1000;
    private static final int FORM_PROTOCOL_LIMIT = 2000;
    private static final int REVIEW_REASON_LIMIT = 240;
    private static final int WARRANT_REASON_LIMIT = 240;

    private final StrajaContext ctx;
    private final PlayerService players;
    private final AuditService audit;
    private final PrisonRoleplayUseCase prison;
    private DebtService debt;
    private long lastTickAt;
    private long lastPersistAt;
    private Consumer<Fine> finePaidHook = fine -> {};
    private Consumer<FineTask> fineRefusedHook = task -> {};
    private BiConsumer<PlayerGateway, Fine> fineVoidedHook = (actor, fine) -> {};

    public FineService(StrajaContext ctx, PlayerService players, AuditService audit,
                       PrisonRoleplayUseCase prison) {
        this.ctx = ctx;
        this.players = players;
        this.audit = audit;
        this.prison = prison;
    }

    public void onFinePaid(Consumer<Fine> hook) {
        this.finePaidHook = hook == null ? fine -> {} : hook;
    }

    public void onFineRefused(Consumer<FineTask> hook) {
        this.fineRefusedHook = hook == null ? task -> {} : hook;
    }

    /** Called after an authorized appeal permanently voids a fine. */
    public void onFineVoided(BiConsumer<PlayerGateway, Fine> hook) {
        this.fineVoidedHook = hook == null ? (actor, fine) -> {} : hook;
    }

    /** DEBT-1: the debt ledger records every reception payment (FINE_PAY). */
    public void useDebt(DebtService service) {
        this.debt = service;
    }

    private StrajaPolicies p() {
        return ctx.policies();
    }

    private com.dwurdy.straja.domain.model.Sentence findSentence(String id) {
        if (id == null || id.isEmpty()) return null;
        for (var s : ctx.prison().read().sentences) if (s != null && id.equals(s.id)) return s;
        return null;
    }

    private long now() {
        return ctx.clock().nowMillis();
    }

    /** On-duty guard (rank ≥ Stagiar) — used for fine issuance, notifications
     *  and the jailer-assault exemption. Distinct from custody enforcement,
     *  which is capability-based and duty-independent. */
    private boolean onDutyGuard(PlayerGateway player) {
        var state = players.state(player);
        return state.duty && state.rank >= 1;
    }

    private SetupData.Location location(String key) {
        return ctx.setup().read().location(key);
    }

    private static boolean near(PlayerGateway player, SetupData.Location at, double radius) {
        if (at == null) return false;
        if (at.dimension != null && !at.dimension.equals(player.dimension())) return false;
        double dx = player.x() - at.x, dy = player.y() - at.y, dz = player.z() - at.z;
        return dx * dx + dy * dy + dz * dz <= radius * radius;
    }

    private static boolean near(PlayerGateway player, PlayerGateway other, double radius) {
        String dimension = player.dimension();
        if (dimension == null ? other.dimension() != null : !dimension.equals(other.dimension())) {
            return false;
        }
        double dx = player.x() - other.x(), dy = player.y() - other.y(), dz = player.z() - other.z();
        return dx * dx + dy * dy + dz * dz <= radius * radius;
    }

    private static String itemId(String name) {
        return "straja:" + name;
    }

    /** Read-only projection of the fine actions currently available to the player. */
    @Override
    public List<AvailableAction> availableActions(PlayerGateway player) {
        FineStore data = ctx.fines().read();
        String key = player.uuid() == null ? "" : player.uuid().toString();
        boolean atReception = near(player, location("receptionist"), 6);
        boolean issueFines = players.hasCapability(player, Capability.ISSUE_FINES);
        boolean reviewer = players.isCommissioner(player)
                || players.hasCapability(player, Capability.REVIEW_APPEALS);
        boolean onDuty = onDutyGuard(player);
        boolean commissioner = players.isCommissioner(player);
        boolean executeArrests = players.hasCapability(player, Capability.EXECUTE_ARRESTS);
        List<AvailableAction> citizen = new java.util.ArrayList<>();
        List<AvailableAction> refuse = new java.util.ArrayList<>();
        List<AvailableAction> review = new java.util.ArrayList<>();
        List<AvailableAction> tasks = new java.util.ArrayList<>();
        for (Fine fine : data.fines) {
            if (fine == null) continue;
            String id = fine.id == null ? "" : fine.id;
            boolean own = PlayerService.identityMatches(player, fine.targetUuid, fine.target);
            if (own && atReception && p().finesEnabled && List.of("ISSUED", "ESCALATED",
                    "ARREST_PENDING", "IN_SENTENCE", "GRACE_AFTER_SENTENCE").contains(fine.status)) {
                citizen.add(new AvailableAction(Action.PAY, id));
            }
            boolean appealable = List.of("ISSUED", "GRACE_AFTER_SENTENCE").contains(fine.status);
            boolean activeAppeal = fine.appeal != null && List.of("PENDING", "UPHELD", "REDUCED",
                    "VOID", "AUTO_WAIVED").contains(fine.appeal.status);
            if (own && atReception && p().appealsEnabled && appealable && !activeAppeal) {
                citizen.add(new AvailableAction(Action.APPEAL, id));
            }
            if (reviewer && atReception && "APPEAL_PENDING".equals(fine.status)
                    && fine.appeal != null && "PENDING".equals(fine.appeal.status)
                    && !key.equals(fine.issuerUuid)) {
                review.add(new AvailableAction(Action.REVIEW_APPEAL, id));
            }
        }
        for (FineTask task : data.tasks) {
            if (task == null) continue;
            String id = task.id == null ? "" : task.id;
            var assignees = task.assignees == null ? List.<String>of() : task.assignees;
            boolean assigned = assignees.contains(key);
            Fine fine = task.fineId != null ? data.find(task.fineId) : null;
            if (atReception && "PRESENTED".equals(task.status) && fine != null
                    && "ARREST_PENDING".equals(fine.status)
                    && PlayerService.identityMatches(player, task.targetUuid, task.target)) {
                refuse.add(new AvailableAction(Action.REFUSE, id));
            }
            if (onDuty && "OPEN".equals(task.status) && !assigned
                    && assignees.size() < Math.max(1, task.maxAssignees)
                    && (!"JAILER_ASSAULT".equals(task.kind) || executeArrests)) {
                tasks.add(new AvailableAction(Action.ACCEPT_TASK, id));
            }
            if ("OPEN".equals(task.status) && ((assigned && onDuty) || commissioner)) {
                tasks.add(new AvailableAction(Action.COMPLETE_TASK, id));
            }
            if ("REFUSED".equals(task.status) && !"HEARING_WARRANT".equals(task.kind)
                    && executeArrests && (assigned || commissioner)) {
                tasks.add(new AvailableAction(Action.ARREST_TASK, id));
            }
            boolean recorded = task.arrestedByUuid != null && task.arrestedByUuid.equals(key);
            if (List.of("ARRESTED", "SUSPECT_KILLED").contains(task.status)
                    && (assigned || recorded)
                    && !ctx.currency().hasReceipt(player, "arrest:" + task.id + ":" + key)) {
                tasks.add(new AvailableAction(Action.CLAIM_TASK_REWARD, id));
            }
        }
        List<AvailableAction> actions = new java.util.ArrayList<>();
        if (issueFines && player.inventory().contains(itemId("fine_book"))) {
            actions.add(new AvailableAction(Action.DRAFT_WRITE, ""));
        }
        if (issueFines && data.drafts.get(key) != null) {
            actions.add(new AvailableAction(Action.DRAFT_STATUS, ""));
        }
        if (onDuty || commissioner) {
            actions.add(new AvailableAction(Action.LIST_TASKS, ""));
        }
        for (AvailableAction action : citizen) {
            if (action.action() == Action.PAY) actions.add(action);
        }
        actions.addAll(refuse);
        for (AvailableAction action : citizen) {
            if (action.action() == Action.APPEAL) actions.add(action);
        }
        if (reviewer && atReception) {
            actions.add(new AvailableAction(Action.LIST_APPEALS, ""));
        }
        actions.addAll(review);
        actions.addAll(tasks);
        if (commissioner || (onDuty && players.state(player).rank >= 4)) {
            actions.add(new AvailableAction(Action.HEARING_WARRANT, ""));
        }
        return List.copyOf(actions);
    }

    @Override
    public Limits limits() {
        return new Limits(
                Math.min(p().fineMaxLawLength, FORM_PROTOCOL_LIMIT),
                Math.min(p().fineMaxDescriptionLength, FORM_PROTOCOL_LIMIT),
                Math.min(p().appealMaxReasonLength, FORM_PROTOCOL_LIMIT),
                REVIEW_REASON_LIMIT,
                WARRANT_REASON_LIMIT);
    }

    private static String joinInts(List<Integer> values) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) sb.append(", ");
            sb.append(values.get(i));
        }
        return sb.toString();
    }

    // ---------------------------------------------------------------- drafts

    @Override
    public boolean writeDraft(PlayerGateway issuer, String targetName, int amount, String law, String description) {
        return writeDraft(issuer, ctx.server().findPlayer(targetName), amount, law, description);
    }

    public boolean writeDraft(PlayerGateway issuer, PlayerGateway target, int amount, String law, String description) {
        if (!p().finesEnabled) {
            issuer.refuse("straja.fine.disabled", "straja.remedy.ask_comisar");
            return false;
        }
        if (!players.hasCapability(issuer, Capability.ISSUE_FINES) || !issuer.inventory().contains(itemId("fine_book"))) {
            issuer.refuse("straja.fine.hold_ledger", "straja.remedy.duty");
            return false;
        }
        if (target == null) {
            issuer.refuse("straja.fine.citizen_offline", "straja.remedy.wait");
            return false;
        }
        if (players.isCommissioner(target)
                || (!players.isCommissioner(issuer)
                        && players.state(target).rank >= players.state(issuer).rank)) {
            issuer.refuse("straja.fine.protected_target", "straja.remedy.fix_retry");
            return false;
        }
        List<Integer> allowed = p().fineAllowedAmounts.stream().sorted().toList();
        if (!allowed.contains(amount)) {
            issuer.refuse("straja.fine.amount_standard", "straja.remedy.fix_retry", joinInts(allowed));
            return false;
        }
        if (law == null || law.isBlank() || law.length() > p().fineMaxLawLength) {
            issuer.refuse("straja.fine.law_required", "straja.remedy.fix_retry", p().fineMaxLawLength);
            return false;
        }
        if (description == null || description.isBlank() || description.length() > p().fineMaxDescriptionLength) {
            issuer.refuse("straja.fine.desc_required", "straja.remedy.fix_retry", p().fineMaxDescriptionLength);
            return false;
        }
        FineStore data = ctx.fines().read();
        FineStore.FineDraft draft = new FineStore.FineDraft();
        draft.target = target.name();
        draft.targetUuid = target.uuid().toString();
        draft.amount = amount;
        draft.law = law.trim();
        draft.description = description.trim();
        draft.writtenAt = now();
        data.drafts.put(issuer.uuid().toString(), draft);
        ctx.fines().write(data);
        issuer.tell(Tr.t("Formularul amenzii este completat. Fă click dreapta pe %s cu Registrul de Amenzi "
                + "pentru emitere.", target.name()));
        return true;
    }

    public String draftText(PlayerGateway issuer) {
        FineStore.FineDraft draft = ctx.fines().read().drafts.get(issuer.uuid().toString());
        return draft == null ? Tr.t("Nu ai formular de amendă.")
                : Tr.t("Formular: %s | %s | %s | %s", draft.target, draft.amount, draft.law, draft.description);
    }

    public boolean issueFromDraft(PlayerGateway issuer, PlayerGateway target) {
        if (!p().finesEnabled) {
            issuer.refuse("straja.fine.disabled", "straja.remedy.ask_comisar");
            return false;
        }
        FineStore data = ctx.fines().read();
        FineStore.FineDraft draft = data.drafts.get(issuer.uuid().toString());
        if (draft == null) {
            issuer.refuse("straja.fine.no_form", "straja.remedy.fix_retry");
            return false;
        }
        if (target == null || !target.uuid().toString().equals(draft.targetUuid)) {
            issuer.refuse("straja.fine.wrong_target", "straja.remedy.fix_retry");
            return false;
        }
        if (!players.hasCapability(issuer, Capability.ISSUE_FINES)
                || players.isCommissioner(target)
                || (!players.isCommissioner(issuer)
                        && players.state(target).rank >= players.state(issuer).rank)) {
            issuer.refuse("straja.fine.auth_matrix", "straja.remedy.ask_comisar");
            return false;
        }
        for (Fine existing : data.fines) {
            if (!existing.issuerUuid.equals(issuer.uuid().toString())
                    || !existing.targetUuid.equals(draft.targetUuid)
                    || existing.issuedAt < draft.writtenAt
                    || existing.amount != draft.amount
                    || !existing.law.equalsIgnoreCase(draft.law)
                    || !existing.description.equalsIgnoreCase(draft.description)
                    || !("ISSUED".equals(existing.status) || "DELIVERY_FAILED".equals(existing.status))) continue;
            if ("DELIVERY_FAILED".equals(existing.status)) {
                if (!target.giveVerified(noticeStack(existing))) {
                    issuer.refuse("straja.fine.notice_pending", "straja.remedy.wait");
                    return false;
                }
                existing.status = "ISSUED";
            }
            data.drafts.remove(issuer.uuid().toString());
            ctx.fines().write(data);
            issuer.refuse("straja.fine.duplicate", "straja.remedy.fix_retry", existing.id);
            return true;
        }
        Fine fine = newIssuedFine(data, issuer.name(), issuer.uuid().toString(), target,
                draft.amount, draft.law, draft.description);
        data.fines.add(fine);
        if (!target.giveVerified(noticeStack(fine))) {
            fine.status = "DELIVERY_FAILED";
            ctx.fines().write(data);
            audit.record(AuditActions.FINE_ISSUE, issuer.name(), issuer.uuid().toString(), target.name(), target.uuid().toString(), AuditResults.FAILED, "inventory_delivery_failed fineId=" + fine.id);
            issuer.refuse("straja.fine.notice_fail", "straja.remedy.ask_comisar");
            return false;
        }
        data.drafts.remove(issuer.uuid().toString());
        ctx.fines().write(data);
        audit.record(AuditActions.FINE_ISSUE, issuer.name(), issuer.uuid().toString(), target.name(), target.uuid().toString(), AuditResults.SUCCESS, "issued fineId=" + fine.id + " amount=" + fine.amount);
        target.tell(Tr.t("Ai primit amenda %s: %s monede pentru %s. Plata se face la recepționistă.", fine.id,
                fine.amount, fine.law));
        issuer.tell(Tr.t("Amenda %s a fost emisă și predată. Registrul rămâne reutilizabil.", fine.id));
        // DEBT-2: a fine landing on an in-custody prisoner triggers the levy.
        levyIfInCustody(fine.targetUuid);
        return true;
    }

    /**
     * KJS-1 — system-side issuance for the legacy command bridges: a release
     * fine scripted by a command block has no officer holding the fine ledger,
     * so the draft/rank/allowed-amount gates do not apply. The record, notice
     * delivery, escalation clocks and custody levy are identical to an
     * officer-issued fine — a notice that cannot fit the inventory keeps the
     * fine ISSUED: the debt stands on the books either way and stays payable
     * at the Receptionist ({@code DELIVERY_FAILED} is the officer-retry path,
     * unreachable for a fire-and-forget script).
     */
    public boolean issueSystem(PlayerGateway issuer, PlayerGateway target,
                               int amount, String law, String description) {
        if (!p().finesEnabled) {
            issuer.refuse("straja.fine.disabled", "straja.remedy.ask_comisar");
            return false;
        }
        if (target == null || target.uuid() == null) {
            issuer.refuse("straja.fine.citizen_offline", "straja.remedy.wait");
            return false;
        }
        if (amount <= 0) {
            issuer.refuse("straja.cmd.failed", "straja.remedy.fix_retry", "amount<=0");
            return false;
        }
        if (law == null || law.isBlank() || law.length() > p().fineMaxLawLength) {
            issuer.refuse("straja.fine.law_required", "straja.remedy.fix_retry", p().fineMaxLawLength);
            return false;
        }
        FineStore data = ctx.fines().read();
        Fine fine = newIssuedFine(data, issuer.name(), issuer.uuid().toString(), target,
                amount, law.trim(), description == null ? "" : description.trim());
        data.fines.add(fine);
        boolean delivered = target.giveVerified(noticeStack(fine));
        ctx.fines().write(data);
        audit.record(AuditActions.FINE_ISSUE, issuer.name(), issuer.uuid().toString(), target.name(),
                target.uuid().toString(), AuditResults.SUCCESS,
                "system_issue fineId=" + fine.id + " amount=" + fine.amount
                        + (delivered ? "" : " notice_undelivered"));
        target.tell(Tr.t("Ai primit amenda %s: %s monede pentru %s. Plata se face la recepționistă.", fine.id,
                fine.amount, fine.law));
        issuer.tell(Tr.t("Amenda %s a fost emisă către %s%s", fine.id, target.name(),
                (delivered ? "." : Tr.t(" (înștiințarea a rămas în registru)."))));
        levyIfInCustody(fine.targetUuid);
        return true;
    }

    /** Shared issued-fine construction: status, issue clock, grace and cycle. */
    private Fine newIssuedFine(FineStore data, String issuer, String issuerUuid,
                               PlayerGateway target, int amount, String law,
                               String description) {
        long issuedAt = now();
        Fine fine = new Fine();
        fine.id = data.nextFineId();
        fine.target = target.name();
        fine.targetUuid = target.uuid().toString();
        fine.issuer = issuer;
        fine.issuerUuid = issuerUuid;
        fine.law = law;
        fine.description = description;
        fine.amount = amount;
        fine.status = "ISSUED";
        fine.issuedAt = issuedAt;
        fine.onlineDays = onlineDays();
        fine.onlineGraceMs = onlineGraceMs();
        fine.onlineElapsedMs = 0;
        fine.onlineLastTickAt = issuedAt;
        fine.recoveryCycle = 1;
        return fine;
    }

    /** DEBT-2: a fine set on an in-custody prisoner sweeps custody coins at once. */
    private void levyIfInCustody(String targetUuid) {
        if (debt == null || !p().debtEnabled || targetUuid == null || targetUuid.isBlank()) return;
        var rec = ctx.prisonerRegister().read().prisoner(targetUuid);
        if (rec == null || rec.status.isReleased()) return;
        debt.levy(targetUuid);
    }

    private ItemSpec noticeStack(Fine fine) {
        return ItemSpec.of(itemId("fine_notice"), 1)
                .withData("StrajaFineId", fine.id)
                .withData("StrajaFineDetails", fine.amount + "|" + fine.law + "|" + fine.description
                        + "|days=" + (fine.onlineDays > 0 ? fine.onlineDays : onlineDays())
                        + "|remainingMin=" + (long) Math.ceil(onlineRemainingMs(fine) / 60000.0))
                .named(Tr.t("Înștiințare de Amendă %s", fine.id));
    }

    // ---------------------------------------------------------------- payment

    public boolean pay(PlayerGateway player, String id) {
        if (!p().finesEnabled) {
            player.refuse("straja.fine.disabled", "straja.remedy.ask_comisar");
            return false;
        }
        FineStore data = ctx.fines().read();
        Fine fine = data.find(id);
        if (fine == null || !PAYABLE_STATUSES.contains(fine.status)) {
            player.refuse("straja.fine.missing", "straja.remedy.reception");
            return false;
        }
        if (!PlayerService.identityMatches(player, fine.targetUuid, fine.target)) {
            player.refuse("straja.fine.not_yours", "straja.remedy.reception");
            return false;
        }
        if (p().finePaymentRequiresReception && !near(player, location("receptionist"), 6)) {
            player.refuse("straja.fine.pay_reception", "straja.remedy.reception");
            return false;
        }
        int due = fine.remaining();
        if (ctx.currency().balanceOf(player) < due) {
            player.refuse("straja.fine.exact_coins", "straja.remedy.reception");
            return false;
        }
        String previousStatus = fine.status;
        fine.status = "PAYMENT_REVIEW";
        Fine.PaymentAttempt attempt = new Fine.PaymentAttempt();
        attempt.amount = due;
        attempt.player = player.name();
        attempt.playerUuid = player.uuid().toString();
        attempt.startedAt = now();
        attempt.previousStatus = previousStatus;
        fine.paymentAttempt = attempt;
        ctx.fines().write(data);
        audit.record(AuditActions.FINE_PAYMENT_REVIEW, player.name(), player.uuid().toString(), player.name(), player.uuid().toString(), AuditResults.STARTED, "payment_boundary fineId=" + fine.id + " amount=" + fine.amount);
        var withdrawal = ctx.currency().withdraw(player, due);
        attempt.removedValue = withdrawal.removed();
        attempt.error = withdrawal.error() == null ? "" : withdrawal.error();
        attempt.sideEffectUnknown = !withdrawal.ok() && withdrawal.removed() > 0;
        if (!withdrawal.ok()) {
            if (!attempt.sideEffectUnknown) {
                fine.status = previousStatus;
                fine.paymentAttempt = null;
            }
            ctx.fines().write(data);
            audit.record(AuditActions.FINE_PAY, player.name(), player.uuid().toString(), player.name(), player.uuid().toString(), AuditResults.FAILED,
                    (fine.paymentAttempt != null ? "payment_review" : "no_debit") + " fineId=" + fine.id + " removedValue=" + withdrawal.removed());
            if (fine.paymentAttempt != null) {
                player.refuse("straja.fine.pay_failed_review", "straja.remedy.wait");
            } else {
                player.refuse("straja.fine.pay_failed", "straja.remedy.retry");
            }
            return false;
        }
        if (debt != null) {
            debt.applyPayment(fine, due, player.name(), player.uuid().toString(), "FINE_PAY");
        } else {
            fine.status = "PAID";
            fine.paidAt = now();
        }
        fine.paymentAttempt = null;
        for (FineTask task : data.tasks) {
            if (fine.id.equals(task.fineId) && List.of("OPEN", "PRESENTED", "REFUSED", "ARREST_PENDING", "ARRESTED").contains(task.status)) {
                task.status = "COMPLETED";
                task.completedAt = now();
            }
        }
        ctx.fines().write(data);
        audit.record(AuditActions.FINE_PAY, player.name(), player.uuid().toString(), player.name(), player.uuid().toString(), AuditResults.SUCCESS, "paid_at_reception fineId=" + fine.id + " amount=" + fine.amount);
        player.tell(Tr.t("Amenda %s a fost plătită la recepționistă.", fine.id));
        finePaidHook.accept(fine);
        return true;
    }

    /** The fine statuses a debtor can still pay — shared by {@link #pay} and bulk settlement. */
    private static final java.util.Set<String> PAYABLE_STATUSES = java.util.Set.of(
            "ISSUED", "ESCALATED", "ARREST_PENDING", "IN_SENTENCE", "GRACE_AFTER_SENTENCE");

    /** Every fine the player still owes, in issue order — the surrender assessment input. */
    public java.util.List<Fine> outstandingFor(PlayerGateway target) {
        if (target == null) return java.util.List.of();
        var out = new java.util.ArrayList<Fine>();
        for (Fine fine : ctx.fines().read().fines) {
            if (fine == null || !PAYABLE_STATUSES.contains(fine.status)
                    || !PlayerService.identityMatches(target, fine.targetUuid, fine.target)
                    || fine.remaining() <= 0) continue;
            out.add(fine);
        }
        return out;
    }

    public record SettleResult(boolean ok, int settled, int total, String reason) {}

    /**
     * Bulk settlement for voluntary surrender: one balance check, one
     * withdrawal, then every payable fine settles through the same ledger
     * {@link #pay} uses — DEBT-1 contribution records when the pooled
     * ledger is wired, recovery tasks completed, paid hooks fired. A
     * withdrawal that fails after removing value flags the fines for
     * commissioner review instead of silently keeping the debit.
     */
    public SettleResult settleAllFor(PlayerGateway target) {
        if (!p().finesEnabled) return new SettleResult(false, 0, 0, "fines_disabled");
        FineStore data = ctx.fines().read();
        var outstanding = new java.util.ArrayList<Fine>();
        for (Fine fine : data.fines) {
            if (fine == null || !PAYABLE_STATUSES.contains(fine.status)
                    || target == null
                    || !PlayerService.identityMatches(target, fine.targetUuid, fine.target)
                    || fine.remaining() <= 0) continue;
            outstanding.add(fine);
        }
        if (outstanding.isEmpty()) return new SettleResult(true, 0, 0, "");
        int total = outstanding.stream().mapToInt(Fine::remaining).sum();
        if (!ctx.currency().available() || ctx.currency().balanceOf(target) < total) {
            return new SettleResult(false, 0, total, "insufficient_funds");
        }
        var withdrawal = ctx.currency().withdraw(target, total);
        if (!withdrawal.ok()) {
            // The provider contract permits a partial debit on failure —
            // park every unpaid fine in review so no coins vanish unseen.
            if (withdrawal.removed() > 0) {
                for (Fine fine : outstanding) {
                    var attempt = new Fine.PaymentAttempt();
                    attempt.amount = fine.remaining();
                    attempt.player = target.name();
                    attempt.playerUuid = target.uuid().toString();
                    attempt.startedAt = now();
                    attempt.previousStatus = fine.status;
                    attempt.removedValue = withdrawal.removed();
                    attempt.error = withdrawal.error() == null ? "" : withdrawal.error();
                    attempt.sideEffectUnknown = true;
                    fine.paymentAttempt = attempt;
                    fine.status = "PAYMENT_REVIEW";
                }
                ctx.fines().write(data);
            }
            audit.record(AuditActions.FINE_PAY, target.name(), target.uuid().toString(),
                    target.name(), target.uuid().toString(), AuditResults.FAILED,
                    "surrender_settle no_settle removedValue=" + withdrawal.removed());
            return new SettleResult(false, 0, total, "withdraw_failed");
        }
        for (Fine fine : outstanding) {
            int due = fine.remaining();
            if (debt != null) {
                debt.applyPayment(fine, due, target.name(), target.uuid().toString(), "SURRENDER");
            } else {
                fine.status = "PAID";
                fine.paidAt = now();
            }
            fine.paymentAttempt = null;
            for (FineTask task : data.tasks) {
                if (fine.id.equals(task.fineId) && List.of("OPEN", "PRESENTED", "REFUSED",
                        "ARREST_PENDING", "ARRESTED").contains(task.status)) {
                    task.status = "COMPLETED";
                    task.completedAt = now();
                }
            }
            audit.record(AuditActions.FINE_PAY, target.name(), target.uuid().toString(),
                    target.name(), target.uuid().toString(), AuditResults.SUCCESS,
                    "surrender_settle fineId=" + fine.id + " amount=" + due);
        }
        ctx.fines().write(data);
        for (Fine fine : outstanding) finePaidHook.accept(fine);
        return new SettleResult(true, outstanding.size(), total, "");
    }

    /** The fine-amount → sentence mapping, shared with the surrender severity read. */
    public int sentenceDaysFor(int amount) {
        return sentenceDays(amount);
    }

    public boolean recoverPayment(PlayerGateway player, String id, String decision) {
        if (!players.isCommissioner(player)) {
            player.refuse("straja.fine.recover_comisar", "straja.remedy.ask_comisar");
            return false;
        }
        FineStore data = ctx.fines().read();
        Fine fine = data.find(id);
        if (fine == null || !"PAYMENT_REVIEW".equals(fine.status) || fine.paymentAttempt == null) {
            player.refuse("straja.fine.no_pending_payment", "straja.remedy.retry");
            return false;
        }
        Fine.PaymentAttempt attempt = fine.paymentAttempt;
        if (com.dwurdy.straja.domain.model.DecisionWords.is(decision,
                com.dwurdy.straja.domain.model.DecisionWords.FINE_PAYMENT_RETRY)) {
            if (attempt.removedValue > 0 || attempt.sideEffectUnknown) {
                player.refuse("straja.fine.retry_blocked", "straja.remedy.fix_retry");
                return false;
            }
            fine.status = attempt.previousStatus;
            fine.paymentAttempt = null;
            fine.paymentReviewResolvedAt = now();
            ctx.fines().write(data);
            audit.record(AuditActions.FINE_PAYMENT_REVIEW, player.name(), player.uuid().toString(), player.name(), player.uuid().toString(), AuditResults.SUCCESS, "retry_authorized fineId=" + fine.id);
            player.tell(Tr.t("Verificarea a fost închisă fără debitare; plata poate fi încercată din nou."));
            return true;
        }
        if (com.dwurdy.straja.domain.model.DecisionWords.is(decision,
                com.dwurdy.straja.domain.model.DecisionWords.FINE_PAYMENT_PAID)) {
            fine.status = "PAID";
            fine.paidAt = now();
            fine.paymentReviewResolvedAt = now();
            for (FineTask task : data.tasks) {
                if (fine.id.equals(task.fineId) && List.of("OPEN", "PRESENTED", "REFUSED", "ARREST_PENDING", "ARRESTED").contains(task.status)) {
                    task.status = "COMPLETED";
                    task.completedAt = now();
                }
            }
            fine.paymentAttempt = null;
            ctx.fines().write(data);
            audit.record(AuditActions.FINE_PAYMENT_REVIEW, player.name(), player.uuid().toString(), player.name(), player.uuid().toString(), AuditResults.SUCCESS, "marked_paid_by_commissioner fineId=" + fine.id);
            player.tell(Tr.t("Amenda %s a fost marcată ca plătită după verificarea tranzacției.", fine.id));
            finePaidHook.accept(fine);
            return true;
        }
        player.tell(Tr.t("Verificare amendă: %s | status=%s | debitare estimată=%s | debitare observată=%s "
                + "| efect necunoscut=%s. Folosește /straja fine recover %s paid sau retry.", fine.id,
                fine.status, attempt.amount, attempt.removedValue, (attempt.sideEffectUnknown ? "DA" : "NU"),
                fine.id));
        return true;
    }

    // ---------------------------------------------------------------- appeals

    public boolean appeal(PlayerGateway player, String id, String reason) {
        if (!p().appealsEnabled) {
            player.refuse("straja.fine.appeals_off", "straja.remedy.ask_comisar");
            return false;
        }
        if (!near(player, location("receptionist"), 6)) {
            player.refuse("straja.fine.appeal_reception", "straja.remedy.reception");
            return false;
        }
        FineStore data = ctx.fines().read();
        String key = player.uuid().toString();
        FineStore.AppealAbuse abuse = data.appealAbuse.get(key);
        if (abuse != null && abuse.blockedUntil > now()) {
            player.refuse("straja.fine.appeals_blocked_self", "straja.remedy.wait");
            return false;
        }
        Fine fine = data.find(id);
        if (fine == null || !List.of("ISSUED", "GRACE_AFTER_SENTENCE").contains(fine.status)) {
            player.refuse("straja.fine.appeal_state", "straja.remedy.reception");
            return false;
        }
        if (!PlayerService.identityMatches(player, fine.targetUuid, fine.target)) {
            player.refuse("straja.fine.appeal_owner", "straja.remedy.reception");
            return false;
        }
        if (fine.appeal != null && List.of("PENDING", "UPHELD", "REDUCED", "VOID", "AUTO_WAIVED").contains(fine.appeal.status)) {
            player.refuse("straja.fine.appeal_exists", "straja.remedy.retry");
            return false;
        }
        String text = reason == null ? "" : reason.trim();
        if (text.isEmpty() || text.length() > p().appealMaxReasonLength) {
            player.refuse("straja.fine.appeal_reason", "straja.remedy.fix_retry", p().appealMaxReasonLength);
            return false;
        }
        long windowMs = Math.max(1, p().appealAbuseWindowRealDays) * DAY_MS;
        if (abuse == null) {
            abuse = new FineStore.AppealAbuse();
            data.appealAbuse.put(key, abuse);
        }
        abuse.attempts.removeIf(t -> t < now() - windowMs);
        if (abuse.attempts.size() >= Math.max(1, p().appealMaxPerWindow)) {
            abuse.blockedUntil = now() + Math.max(1, p().appealAbuseBlockRealDays) * DAY_MS;
            ctx.fines().write(data);
            audit.record(AuditActions.FINE_APPEAL_BLOCK, player.name(), key, player.name(), key, AuditResults.SUCCESS, "appeal_spam attempts=" + abuse.attempts.size());
            player.refuse("straja.fine.appeals_blocked", "straja.remedy.wait");
            return false;
        }
        long filedAt = now();
        abuse.attempts.add(filedAt);
        Fine.Appeal appeal = new Fine.Appeal();
        appeal.status = "PENDING";
        appeal.id = "FA-" + fine.id;
        appeal.filedAt = filedAt;
        appeal.deadlineAt = filedAt + Math.max(1, p().appealDecisionTimeoutRealDays) * DAY_MS;
        appeal.reason = text;
        appeal.filedBy = player.name();
        appeal.filedByUuid = key;
        appeal.previousStatus = fine.status;
        appeal.previousAmount = fine.amount;
        fine.appeal = appeal;
        fine.status = "APPEAL_PENDING";
        fine.appealSubmittedAt = filedAt;
        fine.appealLastTickAt = filedAt;
        ctx.fines().write(data);
        audit.record(AuditActions.FINE_APPEAL_SUBMIT, player.name(), key, fine.issuer, fine.issuerUuid, AuditResults.SUCCESS, "pending_review fineId=" + fine.id + " appealId=" + appeal.id);
        player.tell(Tr.t("Contestația %s a fost depusă. Plata și escaladarea sunt suspendate până la "
                + "decizie.", appeal.id));
        return true;
    }

    public boolean reviewAppeal(PlayerGateway player, String id, String decision, Integer reducedAmount, String reason) {
        if (!players.hasCapability(player, Capability.REVIEW_APPEALS) && !players.isCommissioner(player)) {
            player.refuse("straja.fine.appeal_judge", "straja.remedy.ask_comisar");
            return false;
        }
        FineStore data = ctx.fines().read();
        Fine fine = data.find(id);
        if (fine == null || !"APPEAL_PENDING".equals(fine.status) || fine.appeal == null) {
            player.refuse("straja.fine.appeal_gone", "straja.remedy.retry");
            return false;
        }
        if (player.uuid().toString().equals(fine.issuerUuid)) {
            player.refuse("straja.fine.appeal_self", "straja.remedy.fix_retry");
            return false;
        }
        String trimmedReason = reason == null ? "" : reason.trim();
        if (trimmedReason.length() > REVIEW_REASON_LIMIT) {
            player.refuse("straja.fine.reason_length", "straja.remedy.fix_retry", REVIEW_REASON_LIMIT);
            return false;
        }
        if (!near(player, location("receptionist"), 6)) {
            player.refuse("straja.fine.appeal_decision_reception", "straja.remedy.reception");
            return false;
        }
        Fine.Appeal appeal = fine.appeal;
        long reviewAt = now();
        boolean voided = false;
        if (com.dwurdy.straja.domain.model.DecisionWords.is(decision,
                com.dwurdy.straja.domain.model.DecisionWords.FINE_UPHOLD)) {
            fine.status = appeal.previousStatus == null || appeal.previousStatus.isEmpty() ? "ISSUED" : appeal.previousStatus;
            fine.onlineLastTickAt = reviewAt;
            appeal.decision = "UPHELD";
        } else if (com.dwurdy.straja.domain.model.DecisionWords.is(decision,
                com.dwurdy.straja.domain.model.DecisionWords.FINE_REDUCE)) {
            if (reducedAmount == null || !p().fineAllowedAmounts.contains(reducedAmount) || reducedAmount >= appeal.previousAmount) {
                player.refuse("straja.fine.reduction_invalid", "straja.remedy.fix_retry");
                return false;
            }
            fine.amount = reducedAmount;
            fine.status = appeal.previousStatus == null || appeal.previousStatus.isEmpty() ? "ISSUED" : appeal.previousStatus;
            fine.onlineLastTickAt = reviewAt;
            appeal.decision = "REDUCED";
            appeal.reducedAmount = reducedAmount;
        } else if (com.dwurdy.straja.domain.model.DecisionWords.is(decision,
                com.dwurdy.straja.domain.model.DecisionWords.FINE_VOID)) {
            fine.status = "WAIVED";
            fine.waivedAt = reviewAt;
            appeal.decision = "VOID";
            voided = true;
        } else {
            player.refuse("straja.fine.decision_invalid", "straja.remedy.fix_retry");
            return false;
        }
        appeal.status = appeal.decision;
        appeal.reviewedAt = reviewAt;
        appeal.reviewedBy = player.name();
        appeal.reviewedByUuid = player.uuid().toString();
        appeal.decisionReason = trimmedReason;
        ctx.fines().write(data);
        if (voided) fineVoidedHook.accept(player, fine);
        audit.record(AuditActions.FINE_APPEAL_REVIEW, player.name(), player.uuid().toString(), fine.target, fine.targetUuid, AuditResults.SUCCESS, appeal.decision + " fineId=" + fine.id + " appealId=" + appeal.id);
        PlayerGateway target = ctx.server().findPlayer(fine.target);
        if (target != null) {
            target.tell(Tr.t("Contestația %s a primit decizia: %s%s", appeal.id, appeal.decision,
                    ("WAIVED".equals(fine.status) ? Tr.t(". Amenda a fost iertată.") : ".")));
        }
        player.tell(Tr.t("Decizia pentru %s a fost înregistrată: %s.", appeal.id, appeal.decision));
        return true;
    }

    // ---------------------------------------------------------------- tasks

    public void listTasks(PlayerGateway player) {
        if (!onDutyGuard(player) && !players.isCommissioner(player)) {
            player.refuse("straja.fine.tasks_rank", "straja.remedy.reception");
            return;
        }
        FineStore data = ctx.fines().read();
        boolean any = false;
        for (FineTask task : data.tasks) {
            if (List.of("ARRESTED", "COMPLETED", "PRESENTED").contains(task.status)) continue;
            if (!task.assignees.isEmpty() && !task.assignees.contains(player.uuid().toString()) && !players.isCommissioner(player)) continue;
            Fine fine = task.fineId == null ? null : data.find(task.fineId);
            String value = fine != null ? String.valueOf(fine.amount) : (task.injuryAmount > 0 ? Tr.t("vătămare %s",
                    task.injuryAmount) : "—");
            player.tell(Tr.t("%s | țintă: %s | tip: %s | %s | străjeri: %s/%s", task.id, task.target,
                    task.kind, value, task.assignees.size(), Math.max(1, task.maxAssignees)));
            any = true;
        }
        if (!any) player.refuse("straja.fine.no_tasks", "straja.remedy.wait");
    }

    public boolean acceptTask(PlayerGateway player, String id) {
        if (!onDutyGuard(player)) {
            player.refuse("straja.fine.task_claim_rank", "straja.remedy.duty");
            return false;
        }
        FineStore data = ctx.fines().read();
        FineTask task = data.findTask(id);
        if (task == null || !"OPEN".equals(task.status)) {
            player.refuse("straja.fine.task_missing", "straja.remedy.retry");
            return false;
        }
        if ("JAILER_ASSAULT".equals(task.kind) && !players.hasCapability(player, Capability.EXECUTE_ARRESTS)) {
            player.refuse("straja.fine.arrest_rank", "straja.remedy.instructor");
            return false;
        }
        String key = player.uuid().toString();
        if (task.assignees.contains(key)) {
            player.refuse("straja.fine.already_in_mission", "straja.remedy.retry");
            return false;
        }
        if (task.assignees.size() >= Math.max(1, task.maxAssignees)) {
            player.refuse("straja.fine.mission_full", "straja.remedy.wait");
            return false;
        }
        task.assignees.add(key);
        if (task.assignee == null) {
            task.assignee = key;
            task.assigneeName = player.name();
        }
        ctx.fines().write(data);
        audit.record(AuditActions.FINE_TASK_ACCEPT, player.name(), key, null, null, AuditResults.SUCCESS, "accepted taskId=" + task.id);
        player.tell(Tr.t("Misiunea %s a fost preluată (%s/%s). Adu cetățeanul la destinație.", task.id,
                task.assignees.size(), Math.max(1, task.maxAssignees)));
        return true;
    }

    public boolean completeTask(PlayerGateway player, String id) {
        if (!onDutyGuard(player)) {
            player.refuse("straja.fine.task_close_rank", "straja.remedy.duty");
            return false;
        }
        FineStore data = ctx.fines().read();
        FineTask task = data.findTask(id);
        if (task == null || !"OPEN".equals(task.status)
                || (!task.assignees.contains(player.uuid().toString()) && !players.isCommissioner(player))) {
            player.refuse("straja.fine.task_not_assigned", "straja.remedy.retry");
            return false;
        }
        if ("HEARING_WARRANT".equals(task.kind)) return completeHearingWarrant(player, data, task);
        if ("JAILER_ASSAULT".equals(task.kind)) return completeJailerAssault(player, data, task);
        PlayerGateway target = ctx.server().findPlayer(task.target);
        if (target == null) {
            player.refuse("straja.fine.target_not_present", "straja.remedy.retry");
            return false;
        }
        var reception = location("receptionist");
        if (reception != null && !near(target, reception, 6)) {
            player.refuse("straja.fine.target_away", "straja.remedy.retry");
            return false;
        }
        Fine fine = data.find(task.fineId);
        if (fine == null) {
            player.refuse("straja.fine.linked_missing", "straja.remedy.ask_comisar");
            return false;
        }
        if (!List.of("ESCALATED", "ARREST_PENDING").contains(fine.status)) {
            player.refuse("straja.fine.not_recoverable", "straja.remedy.retry");
            return false;
        }
        task.status = "PRESENTED";
        task.presentedAt = now();
        task.presentedBy = player.name();
        fine.status = "ARREST_PENDING";
        ctx.fines().write(data);
        audit.record(AuditActions.FINE_PRESENT, player.name(), player.uuid().toString(), target.name(), target.uuid().toString(), AuditResults.SUCCESS, "payment_requested taskId=" + task.id + " fineId=" + fine.id);
        target.tell(Tr.t("Ești la recepționistă pentru plata amenzii %s. Achită amenda la recepționistă "
                + "sau declară-i refuzul (dosar %s).", fine.id, task.id));
        player.tell(Tr.t("Plata a fost solicitată. Arestarea este permisă doar după refuzul explicit al "
                + "cetățeanului."));
        return true;
    }

    private boolean completeHearingWarrant(PlayerGateway player, FineStore data, FineTask task) {
        if (!players.hasCapability(player, Capability.EXECUTE_ARRESTS)) {
            player.refuse("straja.fine.warrant_rank", "straja.remedy.duty");
            return false;
        }
        PlayerGateway target = ctx.server().findPlayer(task.target);
        var office = location("commissionerOffice");
        PlayerGateway commissioner = null;
        for (PlayerGateway candidate : ctx.server().onlinePlayers()) {
            if (players.isCommissioner(candidate) && near(candidate, office, 6)) commissioner = candidate;
        }
        if (target == null || office == null || commissioner == null
                || !near(player, office, 6) || !near(target, office, 6)) {
            player.refuse("straja.fine.hearing_office", "straja.remedy.fix_retry");
            return false;
        }
        task.status = "PRESENTED";
        task.presentedAt = now();
        task.presentedBy = player.name();
        ctx.fines().write(data);
        target.tell(Tr.t("Ai fost adus la audiere. Nu ai fost trimis la pușcărie."));
        commissioner.tell(Tr.t("Mandatul %s a fost executat.", task.id));
        audit.record(AuditActions.HEARING_WARRANT_PRESENT, player.name(), player.uuid().toString(), target.name(), target.uuid().toString(), AuditResults.SUCCESS, "commissioner_present taskId=" + task.id);
        player.tell(Tr.t("Audierea pentru %s a fost înregistrată.", task.id));
        return true;
    }

    private boolean completeJailerAssault(PlayerGateway player, FineStore data, FineTask task) {
        if (!players.hasCapability(player, Capability.EXECUTE_ARRESTS)) {
            player.refuse("straja.fine.arrest_rank", "straja.remedy.duty");
            return false;
        }
        if (!players.isCommissioner(player) && !task.assignees.contains(player.uuid().toString())) {
            player.refuse("straja.fine.mission_not_yours", "straja.remedy.retry");
            return false;
        }
        PlayerGateway target = ctx.server().findPlayer(task.target);
        if (target == null) {
            player.refuse("straja.fine.arrest_offline", "straja.remedy.wait");
            return false;
        }
        if (!near(player, target, p().prisonArrestRadius)) {
            player.refuse("straja.fine.arrest_far", "straja.remedy.retry");
            return false;
        }
        if (prison.activeSentence(target) != null) {
            player.refuse("straja.fine.sentence_active", "straja.remedy.fix_retry");
            return false;
        }
        int days = Math.max(1, task.suggestedSentenceDays > 0 ? task.suggestedSentenceDays : p().prisonDefaultSentenceDays);
        var sentence = prison.arrest(target, task.id, days, player, task.id);
        if (sentence == null) {
            player.refuse("straja.fine.arrest_fail", "straja.remedy.ask_comisar");
            return false;
        }
        task.status = "ARRESTED";
        task.completedAt = now();
        task.arrestedBy = player.name();
        task.arrestedByUuid = player.uuid().toString();
        task.arrestedAt = now();
        ctx.fines().write(data);
        audit.record(AuditActions.JAILER_ASSAULT_ARREST, player.name(), player.uuid().toString(), target.name(), target.uuid().toString(), AuditResults.SUCCESS, "captured_alive taskId=" + task.id + " sentenceId=" + sentence.id);
        player.tell(Tr.t("Arestarea pentru vătămarea Temnicerului a fost înregistrată."));
        payArrestReward(player, task, null, true);
        return true;
    }

    public boolean refusePayment(PlayerGateway player, String taskId) {
        FineStore data = ctx.fines().read();
        FineTask task = data.findTask(taskId);
        if (task == null || !"PRESENTED".equals(task.status)) {
            player.refuse("straja.fine.no_payment_request", "straja.remedy.reception");
            return false;
        }
        if (!PlayerService.identityMatches(player, task.targetUuid, task.target)) {
            player.refuse("straja.fine.refuse_owner", "straja.remedy.reception");
            return false;
        }
        Fine fine = data.find(task.fineId);
        if (fine == null || !"ARREST_PENDING".equals(fine.status)) {
            player.refuse("straja.fine.no_decision_pending", "straja.remedy.retry");
            return false;
        }
        if (!near(player, location("receptionist"), 6)) {
            player.refuse("straja.fine.refuse_location", "straja.remedy.reception");
            return false;
        }
        task.status = "REFUSED";
        task.refusalCount++;
        task.refusedAt = now();
        task.refusedBy = player.name();
        ctx.fines().write(data);
        fineRefusedHook.accept(task);
        audit.record(AuditActions.FINE_REFUSE, player.name(), player.uuid().toString(), player.name(), player.uuid().toString(), AuditResults.SUCCESS, "payment_refused taskId=" + task.id + " fineId=" + fine.id);
        if (task.assignee != null) {
            PlayerGateway assignee = ctx.server().findPlayer(task.assignee);
            if (assignee != null) assignee.tell(Tr.t("Cetățeanul a refuzat plata amenzii %s. Poți executa "
                    + "arestarea conform dosarului %s lângă țintă.", fine.id, task.id));
        }
        player.tell(Tr.t("Refuzul a fost înregistrat. Străjerii pot executa arestarea conform misiunii."));
        return true;
    }

    public boolean arrest(PlayerGateway player, String taskId, Integer commissionerDays) {
        if (!players.hasCapability(player, Capability.EXECUTE_ARRESTS)) {
            player.refuse("straja.fine.execute_rank", "straja.remedy.duty");
            return false;
        }
        FineStore data = ctx.fines().read();
        FineTask task = data.findTask(taskId);
        if (task == null || !List.of("PRESENTED", "REFUSED").contains(task.status)
                || "HEARING_WARRANT".equals(task.kind)
                || (!players.isCommissioner(player) && !task.assignees.contains(player.uuid().toString()))) {
            player.refuse("straja.fine.task_not_assigned", "straja.remedy.retry");
            return false;
        }
        if (!"REFUSED".equals(task.status)) {
            player.refuse("straja.fine.arrest_needs_refusal", "straja.remedy.reception", task.id);
            return false;
        }
        PlayerGateway target = ctx.server().findPlayer(task.target);
        if (target == null) {
            player.refuse("straja.fine.arrest_online_only", "straja.remedy.wait");
            return false;
        }
        Fine fine = data.find(task.fineId);
        if (fine == null || !"ARREST_PENDING".equals(fine.status)) {
            player.refuse("straja.fine.arrest_ineligible", "straja.remedy.retry");
            return false;
        }
        var existing = prison.activeSentence(target);
        if (existing != null && !String.valueOf(task.fineId).equals(existing.fineId)) {
            player.refuse("straja.fine.sentence_overlap", "straja.remedy.ask_comisar");
            return false;
        }
        if (!near(player, target, p().prisonArrestRadius)) {
            player.refuse("straja.fine.execute_far", "straja.remedy.retry");
            return false;
        }
        boolean override = players.isCommissioner(player) && commissionerDays != null;
        if (override && commissionerDays < 1) {
            player.refuse("straja.fine.duration_invalid", "straja.remedy.fix_retry");
            return false;
        }
        int days = override ? Math.min(p().prisonMaxSentenceDays, commissionerDays) : sentenceDays(fine.amount);
        var sentence = prison.arrest(target, task.fineId, days, player, task.id);
        if (sentence == null) {
            player.refuse("straja.fine.arrest_fail", "straja.remedy.ask_comisar");
            return false;
        }
        task.status = "ARRESTED";
        task.completedAt = now();
        task.arrestedBy = player.name();
        task.arrestedByUuid = player.uuid().toString();
        task.arrestedAt = now();
        task.refusalReason = "payment_refused";
        fine.status = "IN_SENTENCE";
        fine.sentenceId = sentence.id;
        fine.onlineElapsedMs = 0;
        fine.onlineLastTickAt = 0;
        ctx.fines().write(data);
        audit.record(AuditActions.FINE_ARREST, player.name(), player.uuid().toString(), target.name(), target.uuid().toString(), AuditResults.SUCCESS, "payment_refused taskId=" + task.id + " fineId=" + task.fineId + " sentenceId=" + sentence.id);
        player.tell(Tr.t("Arestul a fost înregistrat: %s.", sentence.id));
        payArrestReward(player, task, fine, true);
        return true;
    }

    // ------------------------------------------------------------ arrest rewards

    /**
     * Computes the bounty for completing an arrest task. The base is the
     * underlying case amount (jailer-assault injury or refused fine); minor
     * fine-recovery cases are divided by {@code arrestMinorDivider}. Alive
     * captures pay {@code arrestAliveMultiplier}×, dead suspects
     * {@code arrestDeathMultiplier}×. The result is clamped to
     * [{@code arrestRewardMinimum}, {@code arrestRewardMaximum}].
     */
    public int arrestRewardAmount(FineTask task, Fine fine, boolean alive) {
        var p = p();
        int base = task.injuryAmount > 0 ? task.injuryAmount
                : fine != null ? Math.max(0, fine.amount) : 0;
        if ("FINE_RECOVERY".equals(task.kind)) {
            base /= Math.max(1, p.arrestMinorDivider);
        }
        long scaled = base * (long) Math.max(0, alive ? p.arrestAliveMultiplier : p.arrestDeathMultiplier);
        return (int) Math.max(p.arrestRewardMinimum, Math.min(p.arrestRewardMaximum, scaled));
    }

    /**
     * Pays the arrest bounty to the officer, enforcing the per-day
     * {@code arrestMaxDailyPayout} cap. The payout is receipt-scoped
     * ("arrest:{taskId}:{uuid}") so a crash or duplicate call cannot pay twice;
     * a surviving receipt is treated as already paid.
     */
    private boolean payArrestReward(PlayerGateway officer, FineTask task, Fine fine, boolean alive) {
        String payoutId = "arrest:" + task.id + ":" + officer.uuid();
        if (ctx.currency().hasReceipt(officer, payoutId)) {
            officer.refuse("straja.fine.reward_paid", "straja.remedy.retry", task.id);
            return true;
        }
        int reward = arrestRewardAmount(task, fine, alive);
        GuardState state = players.state(officer);
        long day = now() / DAY_MS;
        if (state.arrestRewardDay != day) {
            state.arrestRewardDay = day;
            state.arrestRewardDayTotal = 0;
        }
        int payable = Math.min(reward, Math.max(0, p().arrestMaxDailyPayout - state.arrestRewardDayTotal));
        if (payable <= 0) {
            audit.record(AuditActions.ARREST_REWARD, officer.name(), officer.uuid().toString(),
                    task.target, task.targetUuid, AuditResults.FAILED, "daily_cap taskId=" + task.id);
            officer.refuse("straja.fine.daily_reward_cap", "straja.remedy.wait");
            return false;
        }
        if (!ctx.currency().available()) {
            audit.record(AuditActions.ARREST_REWARD, officer.name(), officer.uuid().toString(),
                    task.target, task.targetUuid, AuditResults.FAILED, "currency_unavailable taskId=" + task.id);
            officer.refuse("straja.fine.reward_fail", "straja.remedy.retry");
            return false;
        }
        var payout = ctx.currency().deposit(officer, payable, payoutId);
        if (!payout.ok()) {
            audit.record(AuditActions.ARREST_REWARD, officer.name(), officer.uuid().toString(),
                    task.target, task.targetUuid, AuditResults.FAILED,
                    "taskId=" + task.id + " delivered=" + payout.delivered()
                            + " error=" + payout.error());
            officer.refuse("straja.fine.reward_fail", "straja.remedy.retry");
            return false;
        }
        state.arrestRewardDayTotal += payable;
        players.save(officer.uuid(), state);
        audit.record(AuditActions.ARREST_REWARD, officer.name(), officer.uuid().toString(),
                task.target, task.targetUuid, AuditResults.SUCCESS,
                (alive ? "captured_alive" : "suspect_killed") + " taskId=" + task.id
                        + " amount=" + payable);
        officer.tell(Tr.t("Recompensă de arestare: %s monede%s.", payable,
                (payable < reward ? Tr.t(" (plafon zilnic atins)") : "")));
        return true;
    }

    /**
     * Player-facing reward claim for a terminal arrest task. The persisted
     * task plus the deterministic payout receipt make the claim idempotent:
     * a failed or interrupted delivery stays recoverable on reconnect.
     */
    @Override
    public boolean claimTaskReward(PlayerGateway player, String id) {
        FineStore data = ctx.fines().read();
        FineTask task = data.findTask(id);
        if (task == null || !List.of("ARRESTED", "SUSPECT_KILLED").contains(task.status)) {
            player.refuse("straja.fine.no_reward", "straja.remedy.faq");
            return false;
        }
        String key = player.uuid() == null ? "" : player.uuid().toString();
        boolean assignee = task.assignees != null && task.assignees.contains(key);
        boolean recorded = task.arrestedByUuid != null && task.arrestedByUuid.equals(key);
        if (!assignee && !recorded) {
            player.refuse("straja.fine.reward_owner", "straja.remedy.fix_retry");
            return false;
        }
        Fine fine = task.fineId != null ? data.find(task.fineId) : null;
        return payArrestReward(player, task, fine, "ARRESTED".equals(task.status));
    }

    /**
     * Login recovery: retries arrest bounties whose delivery failed or was
     * interrupted while the officer was offline. The receipt
     * ("arrest:{taskId}:{uuid}") makes the retry idempotent — a surviving
     * receipt is skipped without touching the currency provider.
     */
    @Override
    public void recoverOnLogin(PlayerGateway player) {
        if (player == null || player.uuid() == null) return;
        String key = player.uuid().toString();
        FineStore data = ctx.fines().read();
        for (FineTask task : data.tasks) {
            if (task == null || !List.of("ARRESTED", "SUSPECT_KILLED").contains(task.status)) continue;
            boolean assignee = task.assignees != null && task.assignees.contains(key);
            if (!assignee && !key.equals(task.arrestedByUuid)) continue;
            if (ctx.currency().hasReceipt(player, "arrest:" + task.id + ":" + player.uuid())) continue;
            Fine fine = task.fineId != null ? data.find(task.fineId) : null;
            payArrestReward(player, task, fine, "ARRESTED".equals(task.status));
        }
    }

    /**
     * Suspect killed while an arrest task against them was executable: the task
     * resolves with the reduced death bounty instead of a live capture. Only a
     * guard empowered for the task (assignee or commissioner) collects.
     */
    @Override
    public void suspectKilled(PlayerGateway killer, PlayerGateway victim) {
        if (killer == null || victim == null) return;
        if (!players.hasCapability(killer, Capability.EXECUTE_ARRESTS)) return;
        FineStore data = ctx.fines().read();
        boolean changed = false;
        for (FineTask task : data.tasks) {
            if (!PlayerService.identityMatches(victim, task.targetUuid, task.target)) continue;
            boolean executable = "JAILER_ASSAULT".equals(task.kind) && "OPEN".equals(task.status)
                    || "FINE_RECOVERY".equals(task.kind) && "REFUSED".equals(task.status);
            if (!executable) continue;
            if (!players.isCommissioner(killer) && !task.assignees.contains(killer.uuid().toString())) continue;
            Fine fine = task.fineId != null ? data.find(task.fineId) : null;
            task.status = "SUSPECT_KILLED";
            task.completedAt = now();
            task.arrestedBy = killer.name();
            task.arrestedByUuid = killer.uuid().toString();
            task.arrestedAt = now();
            task.updatedAt = now();
            if (fine != null && "ARREST_PENDING".equals(fine.status)) {
                fine.status = "WRITTEN_OFF";
            }
            changed = true;
            ctx.fines().write(data);
            audit.record(AuditActions.SUSPECT_KILLED, killer.name(), killer.uuid().toString(),
                    victim.name(), victim.uuid().toString(), AuditResults.SUCCESS,
                    "taskId=" + task.id + (fine != null ? " fineId=" + fine.id : ""));
            killer.tell(Tr.t("Suspectul %s a fost ucis. Misiunea %s este închisă; recompensa este redusă.",
                    victim.name(), task.id));
            payArrestReward(killer, task, fine, false);
        }
        if (changed) ctx.fines().write(data);
    }

    @Override
    public boolean issueHearingWarrant(PlayerGateway player, String targetName, String details) {
        return issueHearingWarrant(player, ctx.server().findPlayer(targetName), details);
    }

    public boolean issueHearingWarrant(PlayerGateway player, PlayerGateway target, String details) {
        if (!players.isCommissioner(player)
                && (!onDutyGuard(player) || players.state(player).rank < 4)) {
            player.refuse("straja.fine.warrant_issue_rank", "straja.remedy.ask_comisar");
            return false;
        }
        if (target == null) {
            player.refuse("straja.fine.warrant_offline", "straja.remedy.wait");
            return false;
        }
        if (players.isCommissioner(target)) {
            player.refuse("straja.fine.warrant_self", "straja.remedy.fix_retry");
            return false;
        }
        FineStore data = ctx.fines().read();
        for (FineTask task : data.tasks) {
            if ("HEARING_WARRANT".equals(task.kind) && List.of("OPEN", "PRESENTED").contains(task.status)
                    && target.uuid().toString().equals(task.targetUuid)) {
                player.refuse("straja.fine.warrant_exists", "straja.remedy.retry");
                return false;
            }
        }
        FineTask task = new FineTask();
        task.id = "AW-" + now() + "-" + (data.tasks.size() + 1);
        task.kind = "HEARING_WARRANT";
        task.target = target.name();
        task.targetUuid = target.uuid().toString();
        task.status = "OPEN";
        task.createdAt = now();
        task.missionMinutes = 30;
        task.destination = "commissionerOffice";
        task.warrantReason = details == null || details.isBlank()
                ? Tr.t("Audiere la biroul Comisaru'.")
                : details.substring(0, Math.min(240, details.length()));
        task.signedBy = player.name();
        task.signedByUuid = player.uuid().toString();
        task.maxAssignees = 2;
        data.tasks.add(task);
        ctx.fines().write(data);
        for (PlayerGateway candidate : ctx.server().onlinePlayers()) {
            if (onDutyGuard(candidate)) candidate.tell(Tr.t("Mandat de audiere %s: adu %s la biroul "
                    + "Comisaru'.", task.id, task.target));
        }
        target.tell(Tr.t("Un mandat de audiere a fost pus pe numele tău. Străjerii te vor conduce la "
                + "biroul Comisaru'."));
        audit.record(AuditActions.HEARING_WARRANT_ISSUE, player.name(), player.uuid().toString(), target.name(), target.uuid().toString(), AuditResults.SUCCESS, "signed_warrant taskId=" + task.id);
        player.tell(Tr.t("Mandatul %s a fost emis și semnat de %s.", task.id, player.name()));
        return true;
    }

    /** Creates a JAILER_ASSAULT task when a civilian hurts/kills the jailer. */
    @Override
    public FineTask createJailerAssaultMission(PlayerGateway attacker, String jailerName, String outcome) {
        if (attacker == null || players.isCommissioner(attacker) || onDutyGuard(attacker)) return null;
        FineStore data = ctx.fines().read();
        String result = "KILLED".equalsIgnoreCase(outcome) ? "KILLED" : "WOUNDED";
        String incidentKey = jailerName + ":" + attacker.uuid();
        for (FineTask task : data.tasks) {
            if (!incidentKey.equals(task.incidentKey) || !"OPEN".equals(task.status)) continue;
            if ("KILLED".equals(result) && !"KILLED".equals(task.jailerOutcome)) {
                task.jailerOutcome = "KILLED";
                task.injuryAmount = jailerAssaultAmount("KILLED");
                task.updatedAt = now();
                ctx.fines().write(data);
                audit.record(AuditActions.JAILER_ASSAULT_MISSION, attacker.name(), attacker.uuid().toString(), jailerName, null, AuditResults.SUCCESS, "severity_upgraded taskId=" + task.id);
            }
            return task;
        }
        FineTask task = new FineTask();
        task.id = "JA-" + now() + "-" + (data.tasks.size() + 1);
        task.kind = "JAILER_ASSAULT";
        task.target = attacker.name();
        task.targetUuid = attacker.uuid().toString();
        task.status = "OPEN";
        task.createdAt = now();
        task.missionMinutes = 30;
        task.maxAssignees = Math.max(1, p().jailerAssaultMissionMaxAssignees);
        task.incidentKey = incidentKey;
        task.jailerOutcome = result;
        task.injuryAmount = jailerAssaultAmount(result);
        task.suggestedSentenceDays = Math.max(1, p().jailerAssaultSentenceDays);
        data.tasks.add(task);
        ctx.fines().write(data);
        for (PlayerGateway candidate : ctx.server().onlinePlayers()) {
            if (players.hasCapability(candidate, Capability.EXECUTE_ARRESTS)) {
                candidate.tell(Tr.t("Misiune urgentă %s: arestează %s pentru vătămarea Temnicerului.",
                        task.id, task.target));
            }
        }
        attacker.tell(Tr.t("Un mandat de arest a fost emis pentru vătămarea Temnicerului. Străjerii vor "
                + "veni după tine."));
        audit.record(AuditActions.JAILER_ASSAULT_MISSION, attacker.name(), attacker.uuid().toString(), jailerName, null, AuditResults.SUCCESS, result.toLowerCase() + " taskId=" + task.id);
        return task;
    }

    private int jailerAssaultAmount(String outcome) {
        return "KILLED".equals(outcome) ? Math.max(0, p().jailerAssaultKilledAmount) : Math.max(0, p().jailerAssaultWoundedAmount);
    }

    public boolean cancelFine(PlayerGateway player, String id) {
        if (!players.isCommissioner(player)) {
            player.refuse("straja.fine.cancel_comisar", "straja.remedy.ask_comisar");
            return false;
        }
        FineStore data = ctx.fines().read();
        Fine fine = data.find(id);
        if (fine == null) {
            player.refuse("straja.fine.gone", "straja.remedy.retry");
            return false;
        }
        fine.status = "CANCELLED";
        ctx.fines().write(data);
        player.tell(Tr.t("Amenda a fost anulată."));
        return true;
    }

    public void listFines(PlayerGateway player) {
        FineStore data = ctx.fines().read();
        int shown = 0;
        for (int i = data.fines.size() - 1; i >= 0 && shown < 20; i--) {
            Fine fine = data.fines.get(i);
            if (!players.isCommissioner(player)
                    && !PlayerService.identityMatches(player, fine.targetUuid, fine.target)) continue;
            String remaining = List.of("ISSUED", "GRACE_AFTER_SENTENCE").contains(fine.status)
                    ? Tr.t("%s minute online", (long) Math.ceil(onlineRemainingMs(fine) / 60000.0)) : "—";
            player.tell(Tr.t("%s [%s] %s monede | %s | termen online rămas: %s", fine.id, fine.status,
                    fine.amount, fine.law, remaining));
            shown++;
        }
    }

    public void listAppeals(PlayerGateway player) {
        if (!players.hasCapability(player, Capability.REVIEW_APPEALS) && !players.isCommissioner(player)) {
            player.refuse("straja.fine.appeals_view_rank", "straja.remedy.ask_comisar");
            return;
        }
        FineStore data = ctx.fines().read();
        int shown = 0;
        for (int i = data.fines.size() - 1; i >= 0 && shown < 30; i--) {
            Fine fine = data.fines.get(i);
            if (!"APPEAL_PENDING".equals(fine.status) || fine.appeal == null) continue;
            player.tell(fine.id + " [APPEAL_PENDING] " + fine.target + " | " + fine.appeal.reason);
            shown++;
        }
    }

    /** Debug-only: force an appeal past its decision deadline and re-tick. */
    public boolean debugAppealTimeout(PlayerGateway player, String id) {
        if (!players.isCommissioner(player) || !p().debugEnabled) {
            player.refuse("straja.fine.timeout_debug", "straja.remedy.ask_comisar");
            return false;
        }
        FineStore data = ctx.fines().read();
        Fine fine = data.find(id);
        if (fine == null || !"APPEAL_PENDING".equals(fine.status) || fine.appeal == null) {
            player.refuse("straja.fine.no_appeal_pending", "straja.remedy.retry");
            return false;
        }
        fine.appeal.deadlineAt = now() - 1;
        ctx.fines().write(data);
        lastTickAt = 0;
        tick();
        player.tell(Tr.t("Timeout debug aplicat: verifică dacă %s este WAIVED și AUTO_WAIVED.", fine.id));
        return true;
    }

    // ---------------------------------------------------------------- tick

    @Override
    public void tick() {
        long current = now();
        if (current - lastTickAt < TICK_MS) return;
        lastTickAt = current;
        FineStore data = ctx.fines().read();
        boolean changed = false;
        boolean persistNow = false;
        for (Fine fine : data.fines) {
            if ("APPEAL_PENDING".equals(fine.status) && fine.appeal != null) {
                if (fine.appeal.deadlineAt <= current) {
                    fine.status = "WAIVED";
                    fine.waivedAt = current;
                    fine.appeal.status = "AUTO_WAIVED";
                    fine.appeal.decision = "AUTO_WAIVED";
                    fine.appeal.reviewedAt = current;
                    fine.appeal.reviewedBy = "SYSTEM";
                    fine.appeal.decisionReason = Tr.t("Termen de %s zile reale fără decizie.",
                            p().appealDecisionTimeoutRealDays);
                    persistNow = true;
                    changed = true;
                    PlayerGateway target = ctx.server().findPlayer(fine.target);
                    if (target != null) target.tell(Tr.t("Contestația %s nu a primit decizie în termen. "
                            + "Amenda %s a fost iertată automat.", fine.appeal.id, fine.id));
                    audit.record(AuditActions.FINE_APPEAL_AUTO_WAIVE, null, null, fine.target, fine.targetUuid, AuditResults.SUCCESS, "review_timeout fineId=" + fine.id);
                }
                continue;
            }
            if ("IN_SENTENCE".equals(fine.status)) {
                var sentence = findSentence(fine.sentenceId);
                if (sentence != null && List.of("SERVED", "FORCED_RELEASE", "CANCELLED").contains(sentence.status)) {
                    fine.status = "GRACE_AFTER_SENTENCE";
                    fine.onlineElapsedMs = 0;
                    fine.onlineLastTickAt = current;
                    fine.graceStartedAt = current;
                    fine.recoveryCycle = Math.max(1, fine.recoveryCycle) + 1;
                    fine.taskId = null;
                    changed = true;
                    persistNow = true;
                    PlayerGateway target = ctx.server().findPlayer(fine.target);
                    if (target != null) target.tell(Tr.t("Ai fost eliberat, dar amenda %s rămâne "
                            + "neachitată. Ai %s zile Minecraft online să obții banii înainte de o nouă "
                            + "misiune de recuperare.", fine.id, onlineDays()));
                }
                continue;
            }
            if (!List.of("ISSUED", "GRACE_AFTER_SENTENCE").contains(fine.status)) continue;
            if (fine.onlineGraceMs <= 0) {
                fine.onlineGraceMs = onlineGraceMs();
                changed = true;
            }
            if (fine.onlineElapsedMs < 0) {
                fine.onlineElapsedMs = 0;
                changed = true;
            }
            if (fine.onlineLastTickAt <= 0) {
                fine.onlineLastTickAt = current;
                changed = true;
            }
            if (fine.onlineDays <= 0) {
                fine.onlineDays = onlineDays();
                changed = true;
            }
            if (fine.recoveryCycle <= 0) {
                fine.recoveryCycle = 1;
                changed = true;
            }
            PlayerGateway target = ctx.server().findPlayer(fine.target);
            if (target == null) {
                if (fine.onlineLastTickAt != current) {
                    fine.onlineLastTickAt = current;
                    changed = true;
                }
                continue;
            }
            long previous = fine.onlineLastTickAt > 0 ? fine.onlineLastTickAt : current;
            long elapsed = Math.max(0, Math.min(current - previous, TICK_MS * 5));
            fine.onlineLastTickAt = current;
            fine.onlineElapsedMs = Math.min(fine.onlineGraceMs, fine.onlineElapsedMs + elapsed);
            if (elapsed > 0) changed = true;
            if (fine.onlineElapsedMs < fine.onlineGraceMs) continue;
            fine.status = "ESCALATED";
            fine.escalatedAt = current;
            persistNow = true;
            String taskId = recoveryTaskId(fine);
            fine.taskId = taskId;
            if (data.findTask(taskId) == null) {
                FineTask task = new FineTask();
                task.id = taskId;
                task.kind = "FINE_RECOVERY";
                task.fineId = fine.id;
                task.target = fine.target;
                task.targetUuid = fine.targetUuid;
                task.status = "OPEN";
                task.createdAt = current;
                task.missionMinutes = Math.max(1, p().escalationMissionMinutes);
                task.maxAssignees = fineRecoveryMaxAssignees(fine);
                data.tasks.add(task);
                for (PlayerGateway candidate : ctx.server().onlinePlayers()) {
                    if (onDutyGuard(candidate)) {
                        candidate.tell(Tr.t("Misiune nouă la secretariat: %s. Adu %s la recepționistă "
                                + "pentru amenda restantă.", task.id, fine.target));
                    }
                }
            }
            changed = true;
            audit.record(AuditActions.FINE_ESCALATE, null, null, fine.target, fine.targetUuid, AuditResults.SUCCESS, "online_minecraft_days fineId=" + fine.id + " taskId=" + taskId + " cycle=" + fine.recoveryCycle);
            target.tell(Tr.t("Amenda %s a fost escaladată la secretariat; prezintă-te la recepționistă.",
                    fine.id));
        }
        if (changed && (persistNow || current - lastPersistAt >= PERSIST_MS)) {
            ctx.fines().write(data);
            lastPersistAt = current;
        }
    }

    private String recoveryTaskId(Fine fine) {
        int cycle = Math.max(1, fine.recoveryCycle);
        return cycle == 1 ? "FM-" + fine.id : "FM-" + fine.id + "-R" + cycle;
    }

    private int fineRecoveryMaxAssignees(Fine fine) {
        return Math.max(1, Math.min(4, 1 + fine.amount / 250));
    }

    private int sentenceDays(int amount) {
        Integer configured = p().sentenceDaysByAmount.get(amount);
        if (configured != null && configured > 0) return configured;
        return Math.max(1, p().prisonDefaultSentenceDays);
    }

    public int onlineDays() {
        return Math.max(1, p().fineOnlineDaysUntilEscalation);
    }

    public long onlineGraceMs() {
        return onlineDays() * Math.max(1, p().minecraftDayMinutes) * 60L * 1000L;
    }

    public long onlineRemainingMs(Fine fine) {
        long grace = fine.onlineGraceMs > 0 ? fine.onlineGraceMs : onlineGraceMs();
        return Math.max(0, grace - Math.max(0, fine.onlineElapsedMs));
    }
}
