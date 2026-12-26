package com.dwurdy.straja.application.service;

import com.dwurdy.straja.application.StrajaContext;
import com.dwurdy.straja.application.port.in.GuardDutyUseCase;
import com.dwurdy.straja.application.port.in.GuardRecruitmentUseCase;
import com.dwurdy.straja.application.port.out.CurrencyProvider;
import com.dwurdy.straja.application.port.out.PlayerGateway;
import com.dwurdy.straja.domain.model.DomainEvent;
import com.dwurdy.straja.domain.model.DutyEngine;
import com.dwurdy.straja.domain.model.GuardState;
import com.dwurdy.straja.domain.model.InboxMessage;
import com.dwurdy.straja.domain.model.ItemSpec;
import com.dwurdy.straja.domain.model.PermissionLevel;
import com.dwurdy.straja.domain.model.Rank;
import com.dwurdy.straja.domain.model.Result;
import com.dwurdy.straja.domain.model.SetupChecklist;
import com.dwurdy.straja.domain.model.SetupData;
import com.dwurdy.straja.domain.model.StrajaPolicies;
import com.dwurdy.straja.domain.model.Tr;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import com.dwurdy.straja.domain.model.Text;
import com.dwurdy.straja.domain.model.AuditActions;
import com.dwurdy.straja.domain.model.AuditResults;

/**
 * Player-facing use cases: recruitment, quiz, duty lifecycle, salary, food,
 * kit, merit, resignation/rejoin, inbox and admin rank operations.
 * Ports of the reference flows; all authority checks stay server-side.
 */
public class GuardService implements GuardRecruitmentUseCase, GuardDutyUseCase {
    private static final int QUIZ_PROMPT_MAX_LENGTH = 120;
    private static final String STALE_FORM_KEY = "straja.form.stale";

    private final StrajaContext ctx;
    private final PlayerService players;
    private final AuditService audit;
    private final EquipmentService equipment;
    private final java.util.function.Supplier<String> bootId;
    private java.util.function.Predicate<PlayerGateway> recruitmentEligibility = player -> true;
    private PromotionService v2PromotionService;
    private com.dwurdy.straja.application.service.PersonnelService v2PersonnelService;
    private SettlementService v2SettlementService;
    private java.util.function.Function<UUID, Integer> payrollWage = player -> null;
    private java.util.function.Consumer<PlayerGateway> v2PersonnelProjection = player -> {};
    @FunctionalInterface
    public interface V2PersonnelAuthorization { boolean authorize(PlayerGateway actor, PlayerGateway target, int rank); }
    private V2PersonnelAuthorization v2PersonnelAuthorization;

    /** Optional hook for room auto-assignment (wired by M6 RoomService). */
    public interface RankChangeHook { void onPromotedToGuard(PlayerGateway player); }
    private RankChangeHook roomAutoAssign = p -> {};

    /** Status-change listeners (mission cancellation, room release, ...). All registered hooks run. */
    private final java.util.List<java.util.function.BiConsumer<PlayerGateway, String>> statusChangeHooks =
            new java.util.ArrayList<>();
    public void onStatusChange(java.util.function.BiConsumer<PlayerGateway, String> hook) {
        if (hook != null) this.statusChangeHooks.add(hook);
    }

    private void fireStatusChange(PlayerGateway target, String reason) {
        for (var hook : statusChangeHooks) hook.accept(target, reason);
    }

    public GuardService(StrajaContext ctx, PlayerService players, AuditService audit,
                        EquipmentService equipment) {
        this(ctx, players, audit, equipment, () -> "");
    }

    public GuardService(StrajaContext ctx, PlayerService players, AuditService audit,
                        EquipmentService equipment, java.util.function.Supplier<String> bootId) {
        this.ctx = ctx;
        this.players = players;
        this.audit = audit;
        this.equipment = equipment;
        this.bootId = bootId;
    }

    public void onPromotedToGuard(RankChangeHook hook) {
        if (hook != null) this.roomAutoAssign = hook;
    }

    public void onRecruitmentEligibility(java.util.function.Predicate<PlayerGateway> predicate) {
        this.recruitmentEligibility = predicate == null ? player -> true : predicate;
    }

    /** Installed by the V2 composition root; absent in legacy/unit compatibility contexts. */
    public void useV2Promotions(PromotionService service) { this.v2PromotionService = service; }
    public void useV2Personnel(com.dwurdy.straja.application.service.PersonnelService service) {
        this.v2PersonnelService = service;
    }
    public void useV2Settlements(SettlementService service) { this.v2SettlementService = service; }
    /** Payroll wages (#263) by player; null keeps the configured salary. */
    public void usePayrollWage(java.util.function.Function<UUID, Integer> wage) { this.payrollWage = wage; }
    public void useV2PersonnelProjection(java.util.function.Consumer<PlayerGateway> projection) {
        this.v2PersonnelProjection = projection == null ? player -> {} : projection;
    }
    public void useV2PersonnelAuthorization(V2PersonnelAuthorization authorization) {
        this.v2PersonnelAuthorization = authorization;
    }

    // ------------------------------------------------------------ helpers

    private long now() { return ctx.clock().nowMillis(); }

    /** Hourly wage (§10): the Comisar rate comes from the personnel flag, not
     * rank. V2 members earn their career grade's announced rate — the ladder
     * rungs the legacy level map cannot express (Sergent, Meseriaș, Maior,
     * the whole professional track) still carry their own wage. Legacy
     * players without a personnel record keep the level-keyed rate.
     * §25 hazard pay multiplies every accrual path through this funnel. */
    private int salaryFor(PlayerGateway player, GuardState state) {
        int wage;
        Integer payroll = payrollWage.apply(player.uuid());
        if (payroll != null) {
            wage = payroll;
        } else if (players.isCommissioner(player)) {
            wage = ctx.policies().salaryCommissionerPerHour;
        } else {
            var record = v2PersonnelService != null
                    ? v2PersonnelService.find(player.uuid().toString()) : null;
            wage = record != null && record.active() && record.careerGrade != null
                    ? ctx.policies().salaryPerHour(record.careerGrade)
                    : ctx.policies().salaryPerHour(state.rank);
        }
        var emergency = ctx.emergency().read();
        if (emergency.active && emergency.payMultiplier > 1.0) {
            wage = (int) Math.round(wage * emergency.payMultiplier);
        }
        return wage;
    }

    /** Sergent+ ranks and the commissioner run shifts at will, without patrol. */
    private boolean freeDutyEligible(PlayerGateway player, GuardState state) {
        return players.isCommissioner(player)
                || (state.rank >= ctx.policies().freeDutyMinRank
                && players.hasCapability(player, com.dwurdy.straja.domain.model.Capability.ROUTINE_PATROL));
    }

    private boolean canAuthorize(PlayerGateway actor, String action, String targetName, int targetRank) {
        GuardState actorState = players.state(actor);
        return DutyEngine.canAuthorize(players.isCommissioner(actor), actor.name(), actorState.rank,
                targetName, targetRank, action);
    }

    private static boolean operational(GuardState state) {
        return state.rank >= Rank.TRAINEE.level() && !state.suspended && !state.fired
                && !state.resigned && !state.resignationPending;
    }

    /** Pay earned on this shift that the guard has not been told about yet. */
    private static final class UnreportedPay {
        private long coins;
        private long minutes;
        private DomainEvent last;
    }

    private final java.util.Map<java.util.UUID, UnreportedPay> unreportedPay = new java.util.HashMap<>();

    /**
     * Pay accrues every minute, but a line in chat every minute buries everything
     * else. The first one of a shift shows at once, later ones are added up per
     * service block.
     */
    private void notePay(PlayerGateway player, DomainEvent event) {
        var pay = unreportedPay.get(player.uuid());
        boolean first = pay == null;
        if (first) unreportedPay.put(player.uuid(), pay = new UnreportedPay());
        pay.coins += ((Number) event.data().get("amount")).longValue();
        pay.minutes += ((Number) event.data().get("paidMinutes")).longValue();
        pay.last = event;
        if (first || pay.minutes >= ctx.policies().serviceBlockMinutes) tellPay(player);
    }

    private void tellPay(PlayerGateway player) {
        var pay = unreportedPay.get(player.uuid());
        if (pay == null || pay.coins == 0) return;
        var data = pay.last.data();
        player.tell(Tr.t("You earned +%s coins to your balance (%s paid min, %s/h%s%s).", pay.coins, pay.minutes,
                data.get("hourlyWage"),
                ctx.emergency().read().active ? Tr.t(", hazard pay included") : "",
                Boolean.TRUE.equals(data.get("responseActive"))
                        ? Tr.t(", ×%s response", data.get("responseMultiplier")) : ""));
        pay.coins = 0;
        pay.minutes = 0;
    }

    private void notifyEvents(PlayerGateway player, List<DomainEvent> events) {
        for (DomainEvent event : events) {
            switch (event.type()) {
                case "salary_accrual" -> notePay(player, event);
                case "checkpoint_activated" -> player.tell(Tr.t("Checkpoint reached. The next one opens in %s minutes.", ctx.policies().checkpointUnlockMinutes));
                case "checkpoint_next" -> player.tell(Tr.t("Checkpoint reached. Next: %s.",
                        checkpointPlace(event.data().get("checkpoint"))));
                case "checkpoint_available" -> player.tell(DutyEngine.freeBeat(ctx.policies())
                        ? Tr.t("Checkpoint available: %s.", checkpointPlace(event.data().get("checkpoint")))
                        : Tr.t("Checkpoint available: %s. You have %s minutes.",
                                checkpointPlace(event.data().get("checkpoint")),
                                event.data().get("missionMinutes")));
                case "checkpoint_missed" -> player.tell(Tr.t("You missed the visit to %s; your shift continues. The checkpoint stays active.", checkpointPlace(event.data().get("checkpoint"))));
                case "patrol_round_complete" -> player.tell(Tr.t("Patrol round complete (round %s). Checkpoint %s opens in %s minutes.", event.data().get("round"),
                        checkpointPlace(event.data().get("checkpoint")), ctx.policies().checkpointUnlockMinutes));
                case "patrol_complete" -> player.tell(Tr.t("Patrol finished: %s full rounds. Your shift ends.", event.data().get("rounds")));
                case "duty_ended" -> {
                    tellPay(player);
                    unreportedPay.remove(player.uuid());
                    player.tell(Tr.t("Your shift ended: %s. Your accrued balance was kept.", event.data().get("reason")));
                }
                case "special_started" -> player.tell(Tr.t("Special Duty active. The checkpoint timers are paused."));
                case "patrol_resumed" -> player.tell(DutyEngine.freeBeat(ctx.policies())
                        ? Tr.t("The patrol was resumed. Next beat: %s.",
                                checkpointPlace(event.data().get("checkpoint")))
                        : Tr.t("The patrol was resumed. You have %s minutes for %s.",
                                event.data().get("missionMinutes"),
                                checkpointPlace(event.data().get("checkpoint"))));
                default -> {}
            }
        }
    }

    private boolean applyCoreResult(PlayerGateway player, GuardState state, Result result) {
        if (!result.ok()) {
            refuseCore(player, result.code());
            return false;
        }
        if (!state.duty) restoreDutyFaction(player, state);
        players.save(player.uuid(), state);
        notifyEvents(player, result.events());
        return true;
    }

    // ---------------------------------------------------------------- faction capture/restore (§7)

    /** Moves the guard onto the operational Straja team, remembering their team. */
    private void captureDutyFaction(PlayerGateway player, GuardState state) {
        if (!ctx.policies().captureDutyFaction) return;
        state.dutyCapturedFaction = ctx.factions().teamOf(player);
        state.dutyFactionManaged = true;
        ctx.factions().joinTeam(player, ctx.policies().strajaTeamName);
    }

    /**
     * Restores the captured team. A captured team that no longer exists is
     * flagged loudly instead of guessed; a guard who had no team returns to
     * none.
     */
    private void restoreDutyFaction(PlayerGateway player, GuardState state) {
        if (!state.dutyFactionManaged) return;
        state.dutyFactionManaged = false;
        String captured = state.dutyCapturedFaction;
        state.dutyCapturedFaction = null;
        if (captured == null) {
            ctx.factions().leaveTeam(player);
            return;
        }
        if (ctx.factions().teamExists(captured)) {
            ctx.factions().joinTeam(player, captured);
            return;
        }
        ctx.factions().leaveTeam(player);
        player.tell(Tr.t("Your previous faction \"%s\" no longer exists; you have no team now.", captured));
        audit.record(AuditActions.FACTION_RESTORE_FAILED, "system", player.uuid().toString(),
                player.name(), player.uuid().toString(), AuditResults.FAIL, captured);
    }

    /** Normal (patrol) shifts start and end at the Secretary (§7). */
    private boolean nearSecretary(PlayerGateway player) {
        var secretary = ctx.setup().read().location("secretary");
        if (secretary == null) return true; // unconfigured: fail open, setup checklist flags it
        if (!secretary.dimension.equals(player.dimension())) return false;
        double dx = player.x() - secretary.x;
        double dy = player.y() - secretary.y;
        double dz = player.z() - secretary.z;
        double radius = ctx.policies().secretaryRadiusBlocks;
        return dx * dx + dy * dy + dz * dz <= radius * radius;
    }

    private String coreKey(String code) {
        return switch (code == null ? "" : code) {
            case "rank_required" -> "straja.duty.err.rank_required";
            case "already_on_duty" -> "straja.duty.err.already_on_duty";
            case "suspended" -> "straja.duty.err.suspended";
            case "resignation_pending" -> "straja.duty.err.resignation_pending";
            case "resigned" -> "straja.duty.err.resigned";
            case "fired" -> "straja.duty.err.fired";
            case "route_invalid" -> "straja.duty.err.route_invalid";
            case "not_normal_duty" -> "straja.duty.err.not_normal_duty";
            case "checkpoint_not_active" -> "straja.duty.err.checkpoint_not_active";
            case "wrong_checkpoint" -> "straja.duty.err.wrong_checkpoint";
            case "normal_duty_required" -> "straja.duty.err.normal_duty_required";
            case "special_duty_required" -> "straja.duty.err.special_duty_required";
            case "already_resigned" -> "straja.duty.err.already_resigned";
            case "resignation_not_pending" -> "straja.duty.err.resignation_not_pending";
            case "resignation_wait" -> "straja.duty.err.resignation_wait";
            case "duty_active" -> "straja.duty.err.duty_active";
            default -> "straja.duty.err.unknown";
        };
    }

    private String coreRemedy(String code) {
        return switch (code == null ? "" : code) {
            case "rank_required" -> "straja.remedy.instructor";
            case "already_on_duty", "already_resigned" -> "straja.remedy.status";
            case "suspended", "fired", "route_invalid" -> "straja.remedy.ask_commissioner";
            case "resignation_pending", "resigned", "resignation_wait",
                    "checkpoint_not_active" -> "straja.remedy.wait";
            case "not_normal_duty", "wrong_checkpoint" -> "straja.remedy.retry";
            case "normal_duty_required", "special_duty_required" -> "straja.remedy.fix_retry";
            case "resignation_not_pending", "duty_active" -> "straja.remedy.secretary";
            default -> "straja.remedy.faq";
        };
    }

    private void refuseCore(PlayerGateway player, String code) {
        Object[] args = switch (code == null ? "" : code) {
            case "route_invalid" -> new Object[]{ctx.policies().patrolMinCheckpoints};
            case "checkpoint_not_active" -> new Object[]{ctx.policies().checkpointUnlockMinutes};
            default -> new Object[]{code};
        };
        player.refuse(coreKey(code), coreRemedy(code), args);
    }

    public String prettyTime(Long timestamp) {
        if (timestamp == null) return "—";
        long minutes = Math.max(0, (long) Math.ceil((timestamp - now()) / (double) DutyEngine.MINUTE_MS));
        return minutes + " min";
    }

    // ------------------------------------------------------------ lifecycle

    public boolean invite(PlayerGateway actor, PlayerGateway target) {
        if (!players.isCommissioner(actor)) {
            actor.refuse("straja.duty.invite_commissioner", "straja.remedy.ask_commissioner");
            return false;
        }
        GuardState state = players.state(target);
        if (state.rank >= Rank.TRAINEE.level() || state.resigned || state.fired || state.suspended
                || state.duty || state.resignationPending) {
            actor.refuse("straja.duty.invite_eligible", "straja.remedy.fix_retry");
            audit.record(AuditActions.INVITE, actor.name(), actor.uuid().toString(),
                    target.name(), target.uuid().toString(), AuditResults.REFUSED, "target_not_eligible");
            return false;
        }
        state.invited = true;
        state.fired = false;
        state.suspended = false;
        if (state.rank < Rank.TRAINEE.level()) {
            state.quizIndex = 0;
            state.quizCorrect = 0;
            state.quizPassed = false;
            state.quizCooldownAt = null;
            state.quizOrder = new java.util.ArrayList<>();
        }
        players.save(target.uuid(), state);
        audit.record(AuditActions.INVITE, actor.name(), actor.uuid().toString(),
                target.name(), target.uuid().toString(), AuditResults.SUCCESS, "invited");
        target.tell(ctx.policies().quizEnabled
                ? Tr.t("You were invited to join Straja, the Castle's guard. Go to the Instructor for the "
                        + "exam and training.")
                : Tr.t("You were invited to join Straja, the Castle's guard. Go to the Instructor to start."));
        actor.tell(Tr.t("The invitation was sent to %s.", target.name()));
        return true;
    }

    /** §6: the admission quiz opens for applicants (Recepție) and invited recruits (Comisar bypass). */
    private boolean admissionEligible(GuardState state) {
        return !state.fired && (state.invited || "APPLIED".equals(state.applicationState));
    }

    private void refuseAdmission(PlayerGateway player, GuardState state) {
        if (state.fired) {
            refuseCore(player, "fired");
        } else {
            player.refuse("straja.duty.apply_first", "straja.remedy.reception");
        }
    }

    @Override
    public void applyForStraja(PlayerGateway player) {
        GuardState state = players.state(player);
        if (!recruitmentEligibility.test(player)) {
            player.refuse("straja.duty.record_blocked", "straja.remedy.reception");
            return;
        }
        if (state.fired) {
            refuseCore(player, "fired");
            return;
        }
        if (state.resigned || state.resignationPending) {
            player.refuse("straja.duty.resignation_cooldown", "straja.remedy.ask_commissioner");
            return;
        }
        if (state.suspended) {
            refuseCore(player, "suspended");
            return;
        }
        if (state.rank >= Rank.TRAINEE.level() || state.quizPassed) {
            player.refuse("straja.duty.already_rank", "straja.remedy.instructor", ctx.policies().rankName(state.rank));
            return;
        }
        if (state.invited) {
            player.refuse("straja.duty.has_invite", "straja.remedy.instructor");
            return;
        }
        if ("APPLIED".equals(state.applicationState)) {
            player.refuse("straja.duty.request_pending", "straja.remedy.instructor");
            return;
        }
        state.applicationState = "APPLIED";
        state.appliedAt = now();
        state.applicationRecordedBy = player.name();
        players.save(player.uuid(), state);
        audit.record(AuditActions.APPLICATION, player.name(), player.uuid().toString(),
                player.name(), player.uuid().toString(), AuditResults.SUCCESS, "applied");
        player.tell(ctx.policies().quizEnabled
                ? Tr.t("Application registered at Reception. Go to the Instructor for the admission exam.")
                : Tr.t("Application registered at Reception. Go to the Instructor to start."));
    }

    @Override
    public void recruit(PlayerGateway player) {
        GuardState state = players.state(player);
        if (!admissionEligible(state)) {
            refuseAdmission(player, state);
            return;
        }
        if (state.rank >= Rank.TRAINEE.level()) {
            player.refuse("straja.duty.already_rank", "straja.remedy.instructor", ctx.policies().rankName(state.rank));
            return;
        }
        if (!ctx.policies().quizEnabled) {
            promoteToTrainee(player, state);
            return;
        }
        var question = ensureQuizOrder(state);
        players.save(player.uuid(), state);
        player.tell(Tr.t("The exam at the Instructor has %s questions; you pass with at least %s correct "
                + "answers. %s", ctx.policies().quiz.size(), quizPassThreshold(),
                (question != null ? question.question() : Tr.t("Return to the Instructor for the next question."))));
    }

    /**
     * Players natively belong to other factions; while on Straja duty they act
     * as Străjeri, but the native allegiance stays on record. Self-declared at
     * the receptionist; "none"/blank clears it.
     */
    @Override
    public boolean declareNativeFaction(PlayerGateway player, String faction) {
        return applyNativeFaction(player, player, faction);
    }

    @Override
    public int nativeFactionMaxLength() {
        return ctx.policies().nativeFactionMaxLength;
    }

    /** Commissioner-side native-faction record management. */
    public boolean setNativeFactionFor(PlayerGateway actor, PlayerGateway target, String faction) {
        if (!players.isCommissioner(actor)) {
            actor.refuse("straja.duty.faction_commissioner", "straja.remedy.ask_commissioner");
            return false;
        }
        return applyNativeFaction(actor, target, faction);
    }

    private boolean applyNativeFaction(PlayerGateway actor, PlayerGateway target, String faction) {
        String normalized = faction == null ? "" : faction.trim();
        if (normalized.isEmpty() || normalized.equalsIgnoreCase("none")
                || normalized.equalsIgnoreCase("niciuna") || normalized.equalsIgnoreCase("niciună")) {
            normalized = null;
        } else if (normalized.length() > ctx.policies().nativeFactionMaxLength) {
            actor.refuse("straja.duty.faction_len", "straja.remedy.fix_retry", ctx.policies().nativeFactionMaxLength);
            return false;
        }
        GuardState state = players.state(target);
        state.nativeFaction = normalized;
        players.save(target.uuid(), state);
        audit.record(AuditActions.NATIVE_FACTION, actor.name(), actor.uuid().toString(),
                target.name(), target.uuid().toString(), AuditResults.SUCCESS,
                normalized == null ? "cleared" : normalized);
        if (normalized == null) {
            target.tell(Tr.t("Your native faction was cleared from the Straja register."));
        } else {
            target.tell(Tr.t("Native faction recorded: %s. During a shift you act as a Guard of the Castle.", normalized));
        }
        if (actor != target) {
            actor.tell(Tr.t("The native faction of %s was updated.", target.name()));
        }
        return true;
    }

    /**
     * Commissioner-side specialization management (§2): ranks are the ladder,
     * specializations are independent functions (Instructor/Recrutor, …)
     * recorded on the personnel file.
     */
    public boolean setSpecialization(PlayerGateway actor, PlayerGateway target,
                                     String specialization, boolean grant) {
        if (!players.isCommissioner(actor)) {
            actor.refuse("straja.duty.function_commissioner", "straja.remedy.ask_commissioner");
            return false;
        }
        String name = specialization == null ? "" : specialization.trim();
        if (name.isEmpty() || name.length() > ctx.policies().nativeFactionMaxLength) {
            actor.refuse("straja.duty.function_length", "straja.remedy.fix_retry", ctx.policies().nativeFactionMaxLength);
            return false;
        }
        GuardState state = players.state(target);
        if (state.specializations == null) state.specializations = new java.util.LinkedHashSet<>();
        boolean changed = grant ? state.specializations.add(name) : state.specializations.remove(name);
        if (!changed) {
            actor.tell(target.name() + (grant ? Tr.t(" already has the function ") : Tr.t(" does not have the function ")) + name + ".");
            return false;
        }
        players.save(target.uuid(), state);
        audit.record(AuditActions.SPECIALIZATION, actor.name(), actor.uuid().toString(),
                target.name(), target.uuid().toString(), AuditResults.SUCCESS,
                (grant ? "grant:" : "revoke:") + name);
        target.tell(grant ? Tr.t("You received the function: %s.", name) : Tr.t("The function %s was withdrawn from you.", name));
        actor.tell(target.name() + (grant ? Tr.t(", function ") : Tr.t(", function ")) + name
                + (grant ? Tr.t(" granted.") : Tr.t(" withdrawn.")));
        return true;
    }

    /**
     * Admission quiz order is the configured bank order — the exam is
     * deliberately learnable on the spot, so there is no shuffle. Any stored
     * order that no longer matches the bank (config edit, pre-remodel save)
     * restarts the attempt. No question is left to ask when the exam is
     * turned off, and every caller then lets the applicant in.
     */
    private StrajaPolicies.QuizQuestion ensureQuizOrder(GuardState state) {
        if (!ctx.policies().quizEnabled) return null;
        List<StrajaPolicies.QuizQuestion> quiz = ctx.policies().quiz;
        var bankOrder = new java.util.ArrayList<String>(quiz.size());
        for (StrajaPolicies.QuizQuestion q : quiz) bankOrder.add(q.id());
        boolean valid = bankOrder.equals(state.quizOrder)
                && state.quizIndex >= 0 && state.quizIndex < quiz.size();
        if (!valid) {
            state.quizOrder = bankOrder;
            state.quizIndex = 0;
            state.quizCorrect = 0;
        }
        return state.quizIndex < quiz.size() ? quiz.get(state.quizIndex) : null;
    }

    /** Correct answers needed to pass the current admission bank. */
    private int quizPassThreshold() {
        int size = ctx.policies().quiz.size();
        return Math.max(1, Math.min(ctx.policies().quizPassThreshold, size));
    }

    /** /straja quiz <answer>: admission quiz below Stagiar, training modules after. */
    public void quiz(PlayerGateway player, String answer) {
        GuardState state = players.state(player);
        if (!admissionEligible(state)) {
            refuseAdmission(player, state);
            return;
        }
        if (state.resigned) {
            refuseCore(player, "resigned");
            return;
        }
        if (state.suspended) {
            refuseCore(player, "suspended");
            return;
        }
        if (state.examGrade != null) {
            answerExam(player, state, currentExamQuestionId(player, state), answer);
            return;
        }
        if (state.rank >= Rank.TRAINEE.level() || state.quizPassed) {
            trainingQuiz(player, state, answer);
            return;
        }
        if (ctx.policies().quizEnabled && state.quizCooldownAt != null && state.quizCooldownAt > now()) {
            player.refuse("straja.duty.cooldown", "straja.remedy.wait", prettyTime(state.quizCooldownAt));
            return;
        }
        var item = ensureQuizOrder(state);
        if (item == null) {
            promoteToTrainee(player, state);
            return;
        }
        applyInitialAnswer(player, state, item, answer);
    }

    /** Chat-path exam answers carry no form token — derive it from live state. */
    private String currentExamQuestionId(PlayerGateway player, GuardState state) {
        var target = examTarget(state);
        if (target == null) {
            players.save(player.uuid(), state);
            return "";
        }
        var bank = examBank(target);
        if (bank.isEmpty() || state.examIndex >= bank.size()) {
            state.examGrade = null;
            players.save(player.uuid(), state);
            return "";
        }
        return bank.get(state.examIndex).id();
    }

    @Override
    public Optional<QuizPrompt> currentQuizPrompt(PlayerGateway player) {
        GuardState state = players.state(player);
        if (!admissionEligible(state)) {
            refuseAdmission(player, state);
            return Optional.empty();
        }
        if (state.resigned) {
            refuseCore(player, "resigned");
            return Optional.empty();
        }
        if (state.suspended) {
            refuseCore(player, "suspended");
            return Optional.empty();
        }
        if (state.examGrade != null) {
            return currentExamPrompt(player, state);
        }
        if (state.rank >= Rank.TRAINEE.level() || state.quizPassed) {
            return currentTrainingPrompt(player, state);
        }
        if (ctx.policies().quizEnabled && state.quizCooldownAt != null && state.quizCooldownAt > now()) {
            player.refuse("straja.duty.cooldown", "straja.remedy.wait", prettyTime(state.quizCooldownAt));
            return Optional.empty();
        }
        var item = ensureQuizOrder(state);
        if (item == null) {
            promoteToTrainee(player, state);
            return Optional.empty();
        }
        players.save(player.uuid(), state);
        return Optional.of(new QuizPrompt(item.id(), Tr.t("Straja Recruitment"),
                item.question(), QUIZ_PROMPT_MAX_LENGTH,
                examProgress(state.quizIndex, ctx.policies().quiz.size(), quizPassThreshold())));
    }

    private static String examProgress(int index, int total, int need) {
        return Tr.t("Question %s of %s. You pass with %s correct answers.", index + 1, total, need);
    }

    @Override
    public Optional<QuizPrompt> nextExamQuestion(PlayerGateway player) {
        GuardState state = players.state(player);
        if (state.suspended || state.resigned || !admissionEligible(state)) return Optional.empty();
        boolean underWay = state.examGrade != null
                ? state.examIndex > 0 && (state.examCooldownAt == null || state.examCooldownAt <= now())
                : state.rank < Rank.TRAINEE.level() && !state.quizPassed && state.quizIndex > 0
                        && (state.quizCooldownAt == null || state.quizCooldownAt <= now());
        return underWay ? currentQuizPrompt(player) : Optional.empty();
    }

    @Override
    public boolean answerQuiz(PlayerGateway player, String expectedQuestionId, String answer) {
        GuardState state = players.state(player);
        if (!admissionEligible(state)) {
            refuseAdmission(player, state);
            return false;
        }
        if (state.resigned) {
            refuseCore(player, "resigned");
            return false;
        }
        if (state.suspended) {
            refuseCore(player, "suspended");
            return false;
        }
        if (state.examGrade != null) {
            return answerExam(player, state, expectedQuestionId, answer);
        }
        if (state.rank >= Rank.TRAINEE.level() || state.quizPassed) {
            return answerTraining(player, state, expectedQuestionId, answer);
        }
        if (ctx.policies().quizEnabled && state.quizCooldownAt != null && state.quizCooldownAt > now()) {
            player.refuse("straja.duty.cooldown", "straja.remedy.wait", prettyTime(state.quizCooldownAt));
            return false;
        }
        var item = ensureQuizOrder(state);
        if (item == null) {
            promoteToTrainee(player, state);
            return false;
        }
        if (expectedQuestionId == null || expectedQuestionId.isBlank()
                || !expectedQuestionId.equals(item.id())) {
            player.refuse(STALE_FORM_KEY, "straja.remedy.instructor");
            return false;
        }
        applyInitialAnswer(player, state, item, answer);
        return true;
    }

    private void promoteToTrainee(PlayerGateway player, GuardState state) {
        state.quizPassed = true;
        state.rank = Rank.TRAINEE.level();
        state.applicationState = "AUTHORIZED";
        state.invited = true;
        players.save(player.uuid(), state);
        roomAutoAssign.onPromotedToGuard(player);
        grantRankUp(player, state, Rank.TRAINEE.level());
        player.tell(ctx.policies().quizEnabled
                ? Tr.t("Quiz passed. You are now a Trainee.") : Tr.t("You are now a Trainee."));
    }

    /**
     * Rank-up reward: credits {@code promotionBonusHours × salaryPerHour(rank)}
     * to the unpaid-salary balance and attempts the permanent rank kit.
     * The kit is owned gear — old equipment is never taken back; when the
     * inventory cannot take it, {@code kitClaimedRank} stays below the rank so
     * the kit remains claimable.
     */
    private void grantRankUp(PlayerGateway player, GuardState state, int rank) {
        int bonus = Math.max(0, ctx.policies().promotionBonusHours)
                * Math.max(0, ctx.policies().salaryPerHour(rank));
        if (bonus > 0) {
            state.unpaidSalary += bonus;
            players.save(player.uuid(), state);
            player.tell(Tr.t("Promotion bonus: %s coins to your balance (%sh × %s/h).", bonus,
                    ctx.policies().promotionBonusHours, ctx.policies().salaryPerHour(rank)));
        }
        audit.record(AuditActions.RANK_GRANT, player.name(), player.uuid().toString(),
                player.name(), player.uuid().toString(), AuditResults.SUCCESS,
                "rank=" + rank + (bonus > 0 ? ",bonus=" + bonus : ""));
        if (state.kitClaimedRank < rank) equipment.giveKit(player, state);
    }

    /**
     * Scored admission answer: each question is answered once, right or wrong,
     * with immediate feedback. Passing needs {@code quizPassThreshold} correct
     * out of the whole bank; the attempt ends early once the threshold is
     * unreachable, and a failed attempt applies the cooldown and a full retake.
     */
    private void applyInitialAnswer(PlayerGateway player, GuardState state,
                                    StrajaPolicies.QuizQuestion item, String answer) {
        List<StrajaPolicies.QuizQuestion> quiz = ctx.policies().quiz;
        int total = quiz.size();
        if (item.accepts(answer)) {
            state.quizCorrect += 1;
            player.tell(Tr.t("Correct answer (%s/%s).", state.quizCorrect, total));
        } else {
            player.tell(Tr.t("Wrong answer: the correct answer was: %s (%s/%s).", item.answers().get(0),
                    state.quizCorrect, total));
        }
        state.quizIndex += 1;
        state.quizCooldownAt = null;
        int need = quizPassThreshold();
        boolean finished = state.quizIndex >= total;
        boolean hopeless = state.quizCorrect + (total - state.quizIndex) < need;
        if (finished && state.quizCorrect >= need) {
            int score = state.quizCorrect;
            promoteToTrainee(player, state);
            player.tell(Tr.t("Exam passed: %s/%s correct answers.", score, total));
            return;
        }
        if (finished || hopeless) {
            int score = state.quizCorrect;
            state.quizCooldownAt = now() + ctx.policies().quizCooldownMinutes * DutyEngine.MINUTE_MS;
            state.quizIndex = 0;
            state.quizCorrect = 0;
            state.quizOrder = new java.util.ArrayList<>();
            players.save(player.uuid(), state);
            player.tell(Tr.t("Exam failed: %s/%s correct, you need %s. You can start again in %s minutes.",
                    score, total, need, ctx.policies().quizCooldownMinutes));
            audit.record(AuditActions.QUIZ, player.name(), player.uuid().toString(),
                    player.name(), player.uuid().toString(), AuditResults.REFUSED,
                    "score=" + score + "/" + total + " need=" + need);
            return;
        }
        players.save(player.uuid(), state);
        var next = quiz.get(state.quizIndex);
        player.tell(Tr.t("Question %s/%s: %s", (state.quizIndex + 1), total, next.question()));
    }

    private Optional<QuizPrompt> currentTrainingPrompt(PlayerGateway player, GuardState state) {
        if (state.rank < Rank.TRAINEE.level()) {
            player.refuse("straja.duty.quiz_rank", "straja.remedy.instructor");
            return Optional.empty();
        }
        if (state.trainingQuizCooldownAt != null && state.trainingQuizCooldownAt > now()) {
            player.refuse("straja.duty.cooldown", "straja.remedy.wait", prettyTime(state.trainingQuizCooldownAt));
            return Optional.empty();
        }
        var item = currentTrainingItem(state);
        players.save(player.uuid(), state);
        if (item == null) {
            player.refuse("straja.duty.no_modules", "straja.remedy.instructor");
            return Optional.empty();
        }
        return Optional.of(new QuizPrompt(item.id(), Tr.t("Straja Training"),
                item.question(), QUIZ_PROMPT_MAX_LENGTH));
    }

    private boolean answerTraining(PlayerGateway player, GuardState state,
                                   String expectedQuestionId, String answer) {
        if (state.rank < Rank.TRAINEE.level()) {
            player.refuse("straja.duty.quiz_rank", "straja.remedy.instructor");
            return false;
        }
        if (state.trainingQuizCooldownAt != null && state.trainingQuizCooldownAt > now()) {
            player.refuse("straja.duty.cooldown", "straja.remedy.wait", prettyTime(state.trainingQuizCooldownAt));
            return false;
        }
        var item = currentTrainingItem(state);
        players.save(player.uuid(), state);
        if (item == null) {
            player.refuse("straja.duty.no_modules", "straja.remedy.instructor");
            return false;
        }
        if (expectedQuestionId == null || expectedQuestionId.isBlank()
                || !expectedQuestionId.equals(item.id())) {
            player.refuse(STALE_FORM_KEY, "straja.remedy.instructor");
            return false;
        }
        applyTrainingAnswer(player, state, item, answer);
        return true;
    }

    private void trainingQuiz(PlayerGateway player, GuardState state, String answer) {
        if (state.rank < Rank.TRAINEE.level()) {
            player.refuse("straja.duty.quiz_rank", "straja.remedy.instructor");
            return;
        }
        if (state.trainingQuizCooldownAt != null && state.trainingQuizCooldownAt > now()) {
            player.refuse("straja.duty.cooldown", "straja.remedy.wait", prettyTime(state.trainingQuizCooldownAt));
            return;
        }
        var item = currentTrainingItem(state);
        if (item == null) {
            players.save(player.uuid(), state);
            player.refuse("straja.duty.no_modules", "straja.remedy.instructor");
            return;
        }
        if (answer == null || answer.isBlank()) {
            players.save(player.uuid(), state);
            player.tell(Tr.t("Training %s: %s", item.id(), item.question()));
            return;
        }
        applyTrainingAnswer(player, state, item, answer);
    }

    private void applyTrainingAnswer(PlayerGateway player, GuardState state,
                                     StrajaPolicies.QuizQuestion item, String answer) {
        if (item.accepts(answer)) {
            state.trainingPassed.put(item.id(), true);
            state.trainingQuizId = null;
            state.trainingQuizCooldownAt = null;
            var next = currentTrainingItem(state);
            players.save(player.uuid(), state);
            player.tell(Tr.t("Correct answer. %s", (next != null ? Tr.t("Next module: %s", next.question())
                    : Tr.t("You finished the training available for your rank."))));
            audit.record(AuditActions.TRAINING_QUIZ, player.name(), player.uuid().toString(),
                    player.name(), player.uuid().toString(), AuditResults.SUCCESS, "correct_answer");
        } else {
            state.trainingQuizCooldownAt = now() + ctx.policies().quizCooldownMinutes * DutyEngine.MINUTE_MS;
            players.save(player.uuid(), state);
            player.refuse("straja.duty.quiz_wrong", "straja.remedy.wait");
            audit.record(AuditActions.TRAINING_QUIZ, player.name(), player.uuid().toString(),
                    player.name(), player.uuid().toString(), AuditResults.REFUSED, "wrong_answer");
        }
    }

    private StrajaPolicies.QuizQuestion currentTrainingItem(GuardState state) {
        var available = pendingModules(state);
        if (available.isEmpty()) {
            state.trainingQuizId = null;
            return null;
        }
        var existing = available.stream().filter(q -> q.id().equals(state.trainingQuizId)).findFirst();
        if (existing.isPresent()) return existing.get();
        var selected = available.get(new java.util.Random().nextInt(available.size()));
        state.trainingQuizId = selected.id();
        return selected;
    }

    // ------------------------------------------------------------ trainer: progress, promotion, manual

    @Override
    public TrainingView trainingView(PlayerGateway player) {
        GuardState state = players.state(player);
        return buildTrainingView(player, state);
    }

    private TrainingView buildTrainingView(PlayerGateway player, GuardState state) {
        Integer nextRank = null;
        Integer required = null;
        boolean canPromote = false;
        if (promotableState(state)) {
            nextRank = state.rank + 1;
            // The V2 target's career step keys the shared thresholds table —
            // part-time tracks ask with XP, officer asks stay advisory.
            var target = petitionTarget(player).orElse(null);
            if (target != null && v2PromotionService != null) {
                int blocks = v2PromotionService.requiredBlocks(target);
                required = blocks > 0 ? blocks : null;
            } else {
                required = ctx.policies().promotionServiceBlocks.get(nextRank);
            }
            canPromote = true;
        }
        return new TrainingView(state.rank, state.serviceBlocks, nextRank, required, canPromote,
                hasManual(player), state.rank >= Rank.TRAINEE.level() ? pendingModules(state).size() : 0);
    }

    private boolean promotableState(GuardState state) {
        return state.invited && !state.fired && !state.resigned && !state.suspended
                && !state.resignationPending
                && state.rank >= Rank.TRAINEE.level() && state.rank < Rank.COLONEL.level();
    }

    private List<StrajaPolicies.QuizQuestion> pendingModules(GuardState state) {
        return ctx.policies().trainingQuiz.stream()
                .filter(q -> q.minRank() <= state.rank && !Boolean.TRUE.equals(state.trainingPassed.get(q.id())))
                .toList();
    }

    private boolean hasManual(PlayerGateway player) {
        String manual = ctx.policies().trainingManualItem;
        return manual != null && !manual.isBlank() && player.inventory().countOf(manual) >= 1;
    }

    @Override
    public void showProgress(PlayerGateway player) {
        GuardState state = players.state(player);
        var view = buildTrainingView(player, state);
        player.tell(Tr.t("Rank: %s | service points: %s", ctx.policies().rankName(state.rank),
                state.serviceBlocks));
        var pending = pendingModules(state);
        player.tell(pending.isEmpty()
                ? Tr.t("Theory training: complete for your rank.")
                : Tr.t("Theory training: %s modules left at your rank.", pending.size()));
        if (view.nextRank() == null) {
            player.refuse("straja.duty.no_promotion", "straja.remedy.instructor");
        } else {
            var target = petitionTarget(player).orElse(null);
            boolean examPath = target != null && !target.isProfessional() && !target.isOfficer();
            player.tell(Tr.t("Next rank: %s%s (duty blocks: %s%s).", ctx.policies().rankName(view.nextRank()), (examPath ? Tr.t(", take the exam at the Instructor")
                                : Tr.t(", file the promotion request at the Secretary")), state.serviceBlocks, (view.requiredBlocks() != null ? "/" + view.requiredBlocks() : "")));
        }
    }

    @Override
    public void requestPromotion(PlayerGateway player) {
        v2PersonnelProjection.accept(player);
        var target = petitionTarget(player).orElse(null);
        // Specialist and officer asks stay petitions — a human officer stamps
        // them. Military advancement is a fixed learnable exam at the
        // instructor: the institution decides a pass itself, nobody waits.
        if (target == null || v2PromotionService == null
                || target.isProfessional() || target.isOfficer()) {
            requestPetition(player, "");
            return;
        }
        GuardState state = players.state(player);
        int required = v2PromotionService.requiredBlocks(target);
        if (required > 0 && state.serviceBlocks < required) {
            player.refuse("straja.duty.promotion_xp", "straja.remedy.earn_blocks",
                    state.serviceBlocks + "/" + required);
            return;
        }
        startExam(player, state, target);
    }

    // ------------------------------------------------------------ trainer: promotion exam

    /**
     * Military advancement exam: fixed bank per target grade (the rank's
     * training modules), immediate right-answer feedback, retake after the
     * cooldown. Passing promotes on the spot — the exam is the
     * authorization, so no petition waits on anyone.
     */
    private void startExam(PlayerGateway player, GuardState state,
                           com.dwurdy.straja.domain.model.CareerGrade target) {
        var bank = examBank(target);
        if (bank.isEmpty()) {
            player.refuse("straja.duty.no_exam", "straja.remedy.ask_commissioner");
            return;
        }
        if (state.examCooldownAt != null && state.examCooldownAt > now()) {
            player.refuse("straja.duty.cooldown", "straja.remedy.wait",
                    prettyTime(state.examCooldownAt));
            return;
        }
        state.examGrade = target.savedName();
        state.examIndex = 0;
        state.examCorrect = 0;
        state.examCooldownAt = null;
        players.save(player.uuid(), state);
        player.tell(Tr.t("Promotion exam %s: %s questions; you pass with at least %s correct answers.", ctx.policies().rankName(target), bank.size(), examPassThreshold(bank.size())));
        player.tell(Tr.t("Question 1/%s: %s", bank.size(), bank.get(0).question()));
    }

    private List<StrajaPolicies.QuizQuestion> examBank(
            com.dwurdy.straja.domain.model.CareerGrade target) {
        // Soldier steps are exam-gated; keying by career step lets each new
        // rung draw a deeper pool (SERGEANT at step 3 sees more than STRAJER
        // at step 2) where legacyRankLevel could not tell them apart.
        int step = target.careerStep();
        return ctx.policies().trainingQuiz.stream()
                .filter(q -> q.minRank() <= step)
                .toList();
    }

    private int examPassThreshold(int bankSize) {
        return Math.max(1, Math.min(ctx.policies().quizPassThreshold, bankSize));
    }

    private com.dwurdy.straja.domain.model.CareerGrade examTarget(GuardState state) {
        var target = com.dwurdy.straja.domain.model.CareerGrade.of(state.examGrade);
        if (target == null || target.isOfficer() || target.isProfessional()) {
            // Stale or nonsensical marker — clear it rather than wedge the
            // member out of training prompts; callers persist on their path.
            state.examGrade = null;
            state.examIndex = 0;
            state.examCorrect = 0;
            return null;
        }
        return target;
    }

    private Optional<QuizPrompt> currentExamPrompt(PlayerGateway player, GuardState state) {
        var target = examTarget(state);
        if (target == null) return currentTrainingPrompt(player, state);
        if (state.examCooldownAt != null && state.examCooldownAt > now()) {
            player.refuse("straja.duty.cooldown", "straja.remedy.wait",
                    prettyTime(state.examCooldownAt));
            return Optional.empty();
        }
        var bank = examBank(target);
        if (bank.isEmpty() || state.examIndex >= bank.size()) {
            state.examGrade = null;
            players.save(player.uuid(), state);
            return currentTrainingPrompt(player, state);
        }
        players.save(player.uuid(), state);
        var item = bank.get(state.examIndex);
        return Optional.of(new QuizPrompt(item.id(), Tr.t("Promotion exam %s",
                ctx.policies().rankName(target)), item.question(), QUIZ_PROMPT_MAX_LENGTH,
                examProgress(state.examIndex, bank.size(), examPassThreshold(bank.size()))));
    }

    private boolean answerExam(PlayerGateway player, GuardState state,
                               String expectedQuestionId, String answer) {
        var target = examTarget(state);
        if (target == null) return answerTraining(player, state, expectedQuestionId, answer);
        if (state.examCooldownAt != null && state.examCooldownAt > now()) {
            player.refuse("straja.duty.cooldown", "straja.remedy.wait",
                    prettyTime(state.examCooldownAt));
            return false;
        }
        var bank = examBank(target);
        if (bank.isEmpty() || state.examIndex >= bank.size()) {
            state.examGrade = null;
            players.save(player.uuid(), state);
            return answerTraining(player, state, expectedQuestionId, answer);
        }
        var item = bank.get(state.examIndex);
        if (expectedQuestionId == null || expectedQuestionId.isBlank()
                || !expectedQuestionId.equals(item.id())) {
            player.refuse(STALE_FORM_KEY, "straja.remedy.instructor");
            return false;
        }
        if (answer == null || answer.isBlank()) {
            players.save(player.uuid(), state);
            player.tell(Tr.t("Exam %s: %s", item.id(), item.question()));
            return true;
        }
        int total = bank.size();
        if (item.accepts(answer)) {
            state.examCorrect += 1;
            player.tell(Tr.t("Correct answer (%s/%s).", state.examCorrect, total));
        } else {
            player.tell(Tr.t("Wrong answer: the correct answer was: %s (%s/%s).", item.answers().get(0),
                    state.examCorrect, total));
        }
        state.examIndex += 1;
        int need = examPassThreshold(total);
        boolean finished = state.examIndex >= total;
        boolean hopeless = state.examCorrect + (total - state.examIndex) < need;
        if (finished && state.examCorrect >= need) {
            finishExam(player, state, target);
            return true;
        }
        if (finished || hopeless) {
            int score = state.examCorrect;
            state.examCooldownAt = now() + ctx.policies().quizCooldownMinutes * DutyEngine.MINUTE_MS;
            state.examGrade = null;
            state.examIndex = 0;
            state.examCorrect = 0;
            players.save(player.uuid(), state);
            player.tell(Tr.t("Exam failed: %s/%s correct, you need %s. You can start again in %s minutes.",
                    score, total, need, ctx.policies().quizCooldownMinutes));
            audit.record(AuditActions.TRAINING_QUIZ, player.name(), player.uuid().toString(),
                    player.name(), player.uuid().toString(), AuditResults.REFUSED,
                    "exam=" + target + " score=" + score + "/" + total);
            return true;
        }
        players.save(player.uuid(), state);
        player.tell(Tr.t("Question %s/%s: %s", (state.examIndex + 1), total,
                bank.get(state.examIndex).question()));
        return true;
    }

    private void finishExam(PlayerGateway player, GuardState state,
                            com.dwurdy.straja.domain.model.CareerGrade target) {
        int score = state.examCorrect;
        state.examGrade = null;
        state.examIndex = 0;
        state.examCorrect = 0;
        state.examCooldownAt = null;
        players.save(player.uuid(), state);
        try {
            v2PromotionService.examPassPromote(player.uuid().toString(), target);
        } catch (RuntimeException error) {
            player.refuse("straja.duty.promotion_fail", "straja.remedy.ask_commissioner",
                    error.getMessage());
            return;
        }
        // The V2 record now carries the grade — project it onto legacy rank
        // before granting the rank-up package (bonus + kit + audit).
        v2PersonnelProjection.accept(player);
        GuardState refreshed = players.state(player);
        grantRankUp(player, refreshed, refreshed.rank);
        audit.record(AuditActions.TRAINING_QUIZ, player.name(), player.uuid().toString(),
                player.name(), player.uuid().toString(), AuditResults.SUCCESS,
                "exam_pass=" + target + " score=" + score);
        player.tell(Tr.t("Exam passed: %s correct answers. You are now %s.", score,
                ctx.policies().rankName(target)));
    }

    /**
     * The next legal petition grade for the member, if any. Derived from the
     * V2 personnel record — the legacy rank int projects professionals as
     * CIVIL, so it cannot express a ZILIER → MESTER petition.
     */
    @Override
    public java.util.Optional<com.dwurdy.straja.domain.model.CareerGrade> petitionTarget(PlayerGateway player) {
        GuardState state = players.state(player);
        if (state.fired || state.suspended || state.resigned || state.resignationPending
                || v2PersonnelService == null) {
            return java.util.Optional.empty();
        }
        var record = v2PersonnelService.find(player.uuid().toString());
        if (record == null || !record.active() || record.careerGrade == null) {
            return java.util.Optional.empty();
        }
        return java.util.Optional.ofNullable(record.careerGrade.nextGrade());
    }

    /**
     * Petition promotion: the request goes straight to the Comisar's review
     * queue (READY_FOR_APPROVAL) with an optional reason. Service blocks and
     * training modules stay advisory for the reviewer — they no longer gate
     * the request itself.
     */
    @Override
    public void requestPetition(PlayerGateway player, String reason) {
        if (v2PromotionService == null) {
            player.refuse("straja.duty.promotion_commissioner", "straja.remedy.ask_commissioner", "");
            return;
        }
        // The petition target comes from the V2 record — materialize it from
        // legacy state first so a freshly-quizzed member can petition at once.
        v2PersonnelProjection.accept(player);
        var target = petitionTarget(player).orElse(null);
        if (target == null) {
            player.refuse("straja.duty.promotion_state", "straja.remedy.ask_commissioner");
            return;
        }
        int required = v2PromotionService.requiredBlocks(target);
        GuardState state = players.state(player);
        if (required > 0
                && !v2PromotionService.petitionXpSatisfied(player.uuid().toString(), target)) {
            player.refuse("straja.duty.promotion_xp", "straja.remedy.earn_blocks",
                    state.serviceBlocks + "/" + required);
            return;
        }
        try {
            var application = v2PromotionService.submitPetition(
                    player.uuid().toString(), target, reason);
            audit.record(AuditActions.PROMOTION_PETITION, player.name(), player.uuid().toString(),
                    player.name(), player.uuid().toString(), AuditResults.SUCCESS,
                    "target=" + target + " app=" + application.applicationId);
            player.tell(Tr.t("Promotion request %s (%s) reached the Commissioner for a decision.",
                    application.applicationId, ctx.policies().rankName(target)));
        } catch (IllegalStateException error) {
            if ("DENIED_XP".equals(error.getMessage())) {
                player.refuse("straja.duty.promotion_xp", "straja.remedy.earn_blocks",
                        state.serviceBlocks + "/" + required);
                return;
            }
            player.refuse("straja.duty.promotion_fail", "straja.remedy.ask_commissioner", error.getMessage());
        } catch (RuntimeException error) {
            player.refuse("straja.duty.promotion_fail", "straja.remedy.ask_commissioner", error.getMessage());
        }
    }

    @Override
    public void giveManual(PlayerGateway player) {
        GuardState state = players.state(player);
        if ((!state.invited || state.fired) && state.rank < Rank.TRAINEE.level()) {
            player.refuse("straja.duty.manual_ranks", "straja.remedy.ask_commissioner");
            return;
        }
        if (state.suspended || state.fired || state.resigned) {
            player.refuse("straja.duty.manual_state", "straja.remedy.instructor");
            return;
        }
        if (hasManual(player)) {
            player.refuse("straja.duty.manual_owned", "straja.remedy.fix_retry");
            return;
        }
        var spec = ItemSpec.of(ctx.policies().trainingManualItem, 1);
        if (!player.giveVerified(spec)) {
            player.refuse("straja.duty.manual_full", "straja.remedy.retry");
            return;
        }
        audit.record(AuditActions.TRAINING_MANUAL, player.name(), player.uuid().toString(),
                player.name(), player.uuid().toString(), AuditResults.SUCCESS, "manual_issued");
        player.tell(Tr.t("You received the training manual. Open it to read the rules."));
    }

    // ------------------------------------------------------------ admin rank ops

    public void promote(PlayerGateway actor, PlayerGateway target) {
        if (v2PromotionService != null) {
            v2PersonnelProjection.accept(actor);
            v2PersonnelProjection.accept(target);
            Rank targetRank = Rank.of(players.state(target).rank + 1);
            var targetGrade = targetRank.atLeast(Rank.GUARD)
                    ? com.dwurdy.straja.domain.model.CareerGrade.fromLegacyRank(targetRank) : null;
            if (targetGrade == null) { actor.refuse("straja.duty.target_no_promotion", "straja.remedy.instructor"); return; }
            try {
                v2PromotionService.approveOpen(actor.uuid().toString(), target.uuid().toString(), targetGrade);
                audit.record(AuditActions.PROMOTE, actor.name(), actor.uuid().toString(),
                        target.name(), target.uuid().toString(), AuditResults.SUCCESS, "grade=" + targetGrade);
                actor.tell(Tr.t("%s was promoted through the promotion flow.", target.name()));
                target.tell(Tr.t("The Commissioner approved your promotion."));
            } catch (RuntimeException error) {
                actor.refuse("straja.duty.v2_promotion_refused", "straja.remedy.ask_commissioner", error.getMessage());
            }
            return;
        }
        // Without the V2 stack there is no legal promotion path left — the
        // petition pipeline is the only way a rank moves up. (Production
        // always wires it; this fallback only surfaces in unwired tests.)
        actor.refuse("straja.duty.v2_promotion_refused", "straja.remedy.ask_commissioner",
                Tr.t("the promotion flow is not active"));
    }

    public void demote(PlayerGateway actor, PlayerGateway target) {
        if (!players.isCommissioner(actor)) {
            actor.refuse("straja.duty.demote_commissioner", "straja.remedy.ask_commissioner");
            return;
        }
        GuardState state = players.state(target);
        boolean hasRecord = v2RecordFor(target) != null;
        if (!hasRecord && state.rank <= Rank.CIVIL.level()) {
            actor.refuse("straja.duty.target_civilian", "straja.remedy.fix_retry");
            return;
        }
        var delegated = delegatePersonnelOp(actor, target, "demote");
        if (delegated == PersonnelDelegate.REFUSED) return;
        // A demoted record re-projects immediately — derive the new rank from
        // the fresh projection so a cross-track drop (e.g. Lt → Meșter, which
        // projects to civilian) still ends duty and releases the corps.
        if (delegated == PersonnelDelegate.APPLIED) state = players.state(target);
        int nextRank = delegated == PersonnelDelegate.APPLIED ? state.rank : state.rank - 1;
        if (nextRank < Rank.TRAINEE.level() && state.duty) {
            DutyEngine.endDuty(state, "demoted_to_civil", now(), salaryFor(target, state), ctx.policies());
            restoreDutyFaction(target, state);
        }
        state.rank = nextRank;
        // kitClaimedRank is never lowered: gear already granted stays owned and
        // a later re-promotion cannot re-claim the same rank kit.
        int docked = Math.min(Math.max(0, ctx.policies().demotionServiceBlockCost), (int) state.serviceBlocks);
        if (docked > 0) {
            state.serviceBlocks -= docked;
            target.tell(Tr.t("%s service points were taken after the demotion.", docked));
        }
        players.save(target.uuid(), state);
        if (nextRank < Rank.TRAINEE.level()) fireStatusChange(target, Tr.t("demoted to Civilian"));
        audit.record(AuditActions.DEMOTE, actor.name(), actor.uuid().toString(),
                target.name(), target.uuid().toString(), AuditResults.SUCCESS,
                "rank_changed,serviceBlocksDocked=" + docked);
        target.tell(Tr.t("Demotion: %s.", ctx.policies().rankName(state.rank)));
        actor.tell(Tr.t("%s was demoted.", target.name()));
    }

    private enum PersonnelDelegate { NO_RECORD, APPLIED, REFUSED }

    /**
     * Mirrors a discipline op into the V2 personnel record when one exists —
     * the record is the projection source of truth, so a legacy-only write
     * would be silently reverted on the next state read. APPLIED means the
     * record was updated (caller should re-read state if it needs the new
     * projection); REFUSED means the V2 write was denied and the actor was
     * told — the caller must stop.
     */
    private PersonnelDelegate delegatePersonnelOp(PlayerGateway actor, PlayerGateway target, String op) {
        if (v2PersonnelService == null || target == null) return PersonnelDelegate.NO_RECORD;
        try {
            if (v2PersonnelService.find(target.uuid().toString()) == null)
                return PersonnelDelegate.NO_RECORD;
            switch (op) {
                case "suspend" -> v2PersonnelService.suspend(
                        actor.uuid().toString(), target.uuid().toString(), Tr.t("commissioner discipline"));
                case "fire" -> v2PersonnelService.terminate(
                        actor.uuid().toString(), target.uuid().toString(), Tr.t("commissioner discipline"));
                case "reinstate" -> v2PersonnelService.reinstate(
                        actor.uuid().toString(), target.uuid().toString());
                case "demote" -> v2PersonnelService.demote(
                        actor.uuid().toString(), target.uuid().toString(), Tr.t("commissioner discipline"));
                default -> { }
            }
            return PersonnelDelegate.APPLIED;
        } catch (RuntimeException error) {
            String action = switch (op) {
                case "suspend" -> AuditActions.SUSPEND;
                case "fire" -> AuditActions.FIRE;
                case "reinstate" -> AuditActions.REINSTATE;
                default -> AuditActions.DEMOTE;
            };
            audit.record(action, actor.name(), actor.uuid().toString(),
                    target.name(), target.uuid().toString(),
                    AuditResults.REFUSED, error.getMessage());
            actor.refuse("straja.duty.discipline_refused", "straja.remedy.ask_commissioner",
                    error.getMessage());
            return PersonnelDelegate.REFUSED;
        }
    }

    private com.dwurdy.straja.domain.model.PersonnelRecord v2RecordFor(PlayerGateway target) {
        if (v2PersonnelService == null || target == null) return null;
        return v2PersonnelService.find(target.uuid().toString());
    }

    public void suspend(PlayerGateway actor, PlayerGateway target) {
        if (!players.isCommissioner(actor)) {
            actor.refuse("straja.duty.suspend_commissioner", "straja.remedy.ask_commissioner");
            return;
        }
        GuardState state = players.state(target);
        if (delegatePersonnelOp(actor, target, "suspend") == PersonnelDelegate.REFUSED) return;
        state.suspended = true;
        state.resignationPending = false;
        state.resignationDeadlineAt = null;
        state.resignationRank = null;
        if (state.duty) {
            DutyEngine.endDuty(state, "suspended", now(), salaryFor(target, state), ctx.policies());
            restoreDutyFaction(target, state);
        }
        long docked = Math.min(Math.max(0, ctx.policies().suspensionRequisitionCost), state.requisitionPoints);
        if (docked > 0) {
            state.requisitionPoints -= docked;
            target.tell(Tr.t("%s requisition points were taken after the suspension.", docked));
        }
        players.save(target.uuid(), state);
        fireStatusChange(target, Tr.t("suspended from Straja"));
        audit.record(AuditActions.SUSPEND, actor.name(), actor.uuid().toString(),
                target.name(), target.uuid().toString(), AuditResults.SUCCESS,
                "suspended,requisitionDocked=" + docked);
        target.tell(Tr.t("You were suspended from Straja."));
        actor.tell(Tr.t("%s was suspended.", target.name()));
    }

    /**
     * §14: the Comisar authorizes an experienced person directly at a rank,
     * skipping application/exam — the personnel equivalent of a field
     * commission. Only civilians qualify; existing or former members go
     * through promote/reinstate instead.
     */
    public boolean authorizeAt(PlayerGateway actor, PlayerGateway target, int rank) {
        if (!players.isCommissioner(actor) && !actor.isOp()) {
            actor.refuse("straja.duty.authorize_commissioner", "straja.remedy.ask_commissioner");
            return false;
        }
        if (target == null) {
            actor.refuse("straja.common.player_offline", "straja.remedy.retry");
            return false;
        }
        if (rank < Rank.TRAINEE.level() || rank > Rank.COLONEL.level()) {
            actor.refuse("straja.duty.rank_invalid", "straja.remedy.fix_retry");
            return false;
        }
        if (v2PersonnelAuthorization != null && !v2PersonnelAuthorization.authorize(actor, target, rank)) {
            actor.refuse("straja.duty.v2_auth_refused", "straja.remedy.ask_commissioner");
            return false;
        }
        GuardState state = players.state(target);
        if (state.rank > 0 || state.fired || state.resigned || state.suspended) {
            actor.refuse("straja.duty.has_record", "straja.remedy.fix_retry", target.name());
            return false;
        }
        state.rank = rank;
        state.invited = true;
        state.applicationState = "AUTHORIZED";
        state.applicationRecordedBy = actor.name();
        players.save(target.uuid(), state);
        roomAutoAssign.onPromotedToGuard(target);
        grantRankUp(target, state, rank);
        audit.record(AuditActions.PERSONNEL_AUTHORIZE, actor.name(), actor.uuid().toString(),
                target.name(), target.uuid().toString(), AuditResults.SUCCESS, "rank=" + rank);
        target.tell(Tr.t("The Commissioner took you straight into Straja as %s.", ctx.policies().rankName(rank)));
        actor.tell(Tr.t("%s authorized directly as %s.", target.name(), ctx.policies().rankName(rank)));
        return true;
    }

    public boolean reinstate(PlayerGateway actor, PlayerGateway target) {
        if (!players.isCommissioner(actor)) {
            actor.refuse("straja.duty.reinstate_commissioner", "straja.remedy.ask_commissioner");
            return false;
        }
        GuardState state = players.state(target);
        // A V2 record carries its own suspension truth — a trades member
        // (projected rank CIVIL) must still be reinstatable.
        boolean gateFails = v2RecordFor(target) != null
                ? !state.suspended
                : (!state.suspended || state.fired || state.resigned
                        || state.rank < Rank.TRAINEE.level());
        if (gateFails) {
            actor.refuse("straja.duty.rejoin_state", "straja.remedy.ask_commissioner");
            audit.record(AuditActions.REINSTATE, actor.name(), actor.uuid().toString(),
                    target.name(), target.uuid().toString(), AuditResults.REFUSED, "target_not_suspended");
            return false;
        }
        if (delegatePersonnelOp(actor, target, "reinstate") == PersonnelDelegate.REFUSED) return false;
        state.suspended = false;
        players.save(target.uuid(), state);
        roomAutoAssign.onPromotedToGuard(target);
        audit.record(AuditActions.REINSTATE, actor.name(), actor.uuid().toString(),
                target.name(), target.uuid().toString(), AuditResults.SUCCESS, "reinstated");
        target.tell(Tr.t("You were reinstated in Straja as %s.", ctx.policies().rankName(state.rank)));
        actor.tell(Tr.t("%s was reinstated.", target.name()));
        return true;
    }

    public void fire(PlayerGateway actor, PlayerGateway target) {
        if (!players.isCommissioner(actor)) {
            actor.refuse("straja.duty.fire_commissioner", "straja.remedy.ask_commissioner");
            return;
        }
        GuardState state = players.state(target);
        if (delegatePersonnelOp(actor, target, "fire") == PersonnelDelegate.REFUSED) return;
        if (state.duty) {
            DutyEngine.endDuty(state, "fired", now(), salaryFor(target, state), ctx.policies());
            restoreDutyFaction(target, state);
        }
        state.fired = true;
        state.invited = false;
        state.rank = Rank.CIVIL.level();
        state.requisitionPoints = 0;
        state.suspended = false;
        state.resigned = false;
        state.resignedAt = null;
        state.rejoinAvailableAt = null;
        state.formerRank = null;
        state.resignationPending = false;
        state.resignationDeadlineAt = null;
        state.resignationRank = null;
        state.examGrade = null;
        state.examIndex = 0;
        state.examCorrect = 0;
        state.examCooldownAt = null;
        players.save(target.uuid(), state);
        fireStatusChange(target, Tr.t("removed from Straja"));
        audit.record(AuditActions.FIRE, actor.name(), actor.uuid().toString(),
                target.name(), target.uuid().toString(), AuditResults.SUCCESS, "fired");
        target.tell(Tr.t("You were removed from Straja."));
        actor.tell(Tr.t("%s was removed from Straja.", target.name()));
    }

    // ------------------------------------------------------------ duty

    /** Read-only affordances for native surfaces; mutators revalidate anyway. */
    @Override
    public DutyView dutyView(PlayerGateway player) {
        GuardState state = players.state(player);
        boolean activeGuard = state.rank >= Rank.TRAINEE.level()
                && !state.suspended && !state.fired && !state.resigned;
        String checkpointId = "";
        if (state.duty && "NORMAL".equals(state.mode) && "ACTIVE".equals(state.patrolState)
                && state.patrolIndex >= 0 && state.patrolIndex < state.route.size()) {
            checkpointId = state.route.get(state.patrolIndex);
        }
        boolean workEligible = players.hasCapability(player,
                com.dwurdy.straja.domain.model.Capability.PROFESSIONAL_JOBS)
                && !state.suspended && !state.fired && !state.resigned;
        boolean canClaimSalary = (activeGuard || workEligible) && (state.unpaidSalary > 0
                || "PENDING".equals(state.salaryPaymentStatus)
                || "IN_PROGRESS".equals(state.salaryPaymentStatus)
                || "REVIEW".equals(state.salaryPaymentStatus));
        return new DutyView(
                activeGuard,
                activeGuard && !state.duty && !state.resignationPending,
                checkpointId,
                (activeGuard || workEligible && "WORK".equals(state.mode)) && state.duty,
                workEligible && !state.duty && !state.resignationPending,
                canClaimSalary,
                activeGuard,
                activeGuard && state.duty
                        && (state.foodReadyAt == null || state.foodReadyAt <= now()),
                activeGuard && state.kitClaimedRank < state.rank,
                activeGuard && !state.resignationPending,
                state.resignationPending && state.resignationDeadlineAt != null
                        && state.resignationDeadlineAt <= now(),
                state.resignationPending,
                state.resigned && (state.rejoinAvailableAt == null
                        || state.rejoinAvailableAt <= now()));
    }

    public void startDuty(PlayerGateway player) {
        GuardState state = players.state(player);
        if (!players.hasCapability(player, com.dwurdy.straja.domain.model.Capability.ROUTINE_PATROL)) {
            player.refuse("straja.duty.patrol_blocked", "straja.remedy.ask_commissioner");
            return;
        }
        if (state.rank >= Rank.TRAINEE.level()) {
            if (state.resignationPending) { refuseCore(player, "resignation_pending"); return; }
            if (state.resigned) { refuseCore(player, "resigned"); return; }
            if (state.fired) { refuseCore(player, "fired"); return; }
        }
        if (!players.permissionLevel(player, state).atLeast(PermissionLevel.GUARD)) {
            player.refuse("straja.duty.start_rank", "straja.remedy.reception");
            return;
        }
        // §11: an overdue activity report can block a new shift (opt-in).
        if (ctx.policies().reportsEnabled && ctx.policies().reportBlockDutyWhenOverdue
                && !players.isCommissioner(player)) {
            var reports = ctx.reports().read();
            String uuid = player.uuid().toString();
            boolean stamped = com.dwurdy.straja.domain.model.ActivityReports
                    .ensureAnchor(reports, uuid, now());
            stamped |= com.dwurdy.straja.domain.model.ActivityReports
                    .ensureBlockSnapshot(reports, uuid, state.serviceBlocks);
            if (stamped) {
                ctx.reports().write(reports);
            }
            if (com.dwurdy.straja.domain.model.ActivityReports.isOverdue(
                    reports, uuid, now(), ctx.policies().reportIntervalDays * 86_400_000L)) {
                player.refuse("straja.duty.report_overdue", "straja.remedy.secretary");
                return;
            }
        }
        if (freeDutyEligible(player, state)) {
            Result free = DutyEngine.startFreeDuty(state, now(), ctx.policies(),
                    players.isCommissioner(player));
            if (applyCoreResult(player, state, free)) {
                captureDutyFaction(player, state);
                players.save(player.uuid(), state);
                audit.record(AuditActions.DUTY_START, player.name(), player.uuid().toString(),
                        player.name(), player.uuid().toString(), AuditResults.SUCCESS, "free_shift");
                player.tell(Tr.t("Free duty started. You are paid by the hour; end it whenever you like at the "
                        + "Secretary or with /straja stop."));
            }
            return;
        }
        if (!nearSecretary(player)) {
            player.refuse("straja.duty.patrol_at_secretary", "straja.remedy.secretary");
            return;
        }
        SetupData setup = ctx.setup().read();
        var route = setup.checkpoints.stream().filter(SetupData.Checkpoint::isPlaced).map(c -> c.id).toList();
        int minCheckpoints = Math.max(1, ctx.policies().patrolMinCheckpoints);
        if (route.size() < minCheckpoints) {
            player.refuse("straja.duty.no_checkpoints", "straja.remedy.ask_commissioner", minCheckpoints);
            return;
        }
        Result result = DutyEngine.startDuty(state, route, now(), setup.missionMinutes, ctx.policies());
        if (applyCoreResult(player, state, result)) {
            captureDutyFaction(player, state);
            markDutyActivity(player, state, now());
            // §25: snapshot required rounds at shift start so ending the
            // emergency mid-shift does not strand an active patrol.
            var emergency = ctx.emergency().read();
            if (emergency.active) {
                state.requiredRounds = emergency.requiredRounds;
                player.tell(Tr.t("State of emergency active: this shift requires %s full patrol rounds.", state.requiredRounds));
            }
            players.save(player.uuid(), state);
            audit.record(AuditActions.DUTY_START, player.name(), player.uuid().toString(),
                    player.name(), player.uuid().toString(), AuditResults.SUCCESS, "started");
            player.tell(DutyEngine.freeBeat(ctx.policies())
                    ? Tr.t("Shift started. First beat: %s.", checkpointPlace(state.route.get(0)))
                    : Tr.t("Shift started. First checkpoint: %s. You have %s minutes.",
                            checkpointPlace(state.route.get(0)),
                            state.missionMinutes.get(state.route.get(0))));
            player.tell(Tr.t("Walk to the checkpoint: it registers by itself when you arrive."));
        }
    }

    public void checkpoint(PlayerGateway player, String id) {
        GuardState state = players.state(player);
        if (!players.hasCapability(player, com.dwurdy.straja.domain.model.Capability.ROUTINE_PATROL)) {
            player.refuse("straja.duty.patrol_blocked", "straja.remedy.ask_commissioner");
            return;
        }
        if (!players.permissionLevel(player, state).atLeast(PermissionLevel.GUARD)) {
            player.refuse("straja.duty.checkpoint_rank", "straja.remedy.duty");
            return;
        }
        SetupData setup = ctx.setup().read();
        var point = setup.checkpoints.stream().filter(c -> c.id.equals(id)).findFirst().orElse(null);
        if (point == null || !atCheckpoint(player, point)) {
            player.refuse("straja.duty.checkpoint_far", "straja.remedy.checkpoint", checkpointPlace(id));
            return;
        }
        markDutyActivity(player, state, now());
        registerCheckpoint(player, state, setup, point);
    }

    private void registerCheckpoint(PlayerGateway player, GuardState state, SetupData setup,
                                    SetupData.Checkpoint point) {
        String id = point.id;
        Result result = DutyEngine.activateCheckpoint(state, id, now(), salaryFor(player, state), setup.missionMinutes, ctx.policies());
        if (applyCoreResult(player, state, result)) {
            audit.record(AuditActions.DUTY_CHECKPOINT, player.name(), player.uuid().toString(),
                    player.name(), player.uuid().toString(), AuditResults.SUCCESS, id);
            tellBeatContext(player, point);
        }
    }

    /**
     * Called once per second: a patrolling guard who reaches the active checkpoint
     * registers it by being there; until then the action bar points the way.
     * Standing still never registers a round, so an idle guard earns nothing by it.
     */
    @Override
    public void guidePatrol(PlayerGateway player) {
        GuardState state = players.state(player);
        if (!state.duty || !"NORMAL".equals(state.mode) || !"ACTIVE".equals(state.patrolState)
                || state.salaryActivityPaused
                || state.patrolIndex < 0 || state.patrolIndex >= state.route.size()) return;
        String id = state.route.get(state.patrolIndex);
        SetupData setup = ctx.setup().read();
        var point = setup.checkpoints.stream()
                .filter(c -> c.id.equals(id) && c.isPlaced()).findFirst().orElse(null);
        if (point == null) return;
        if (atCheckpoint(player, point)) {
            if (players.hasCapability(player, com.dwurdy.straja.domain.model.Capability.ROUTINE_PATROL)
                    && players.permissionLevel(player, state).atLeast(PermissionLevel.GUARD)) {
                registerCheckpoint(player, state, setup, point);
            }
            return;
        }
        if (ctx.policies().dutyCheckpointGuide) {
            player.actionbar(checkpointGuide(player, point));
        }
    }

    private static final String[] TURNS = {Tr.n("ahead"), Tr.n("ahead to the right"), Tr.n("to the right"),
            Tr.n("behind you to the right"), Tr.n("behind you"), Tr.n("behind you to the left"),
            Tr.n("to the left"), Tr.n("ahead to the left")};

    private static String checkpointGuide(PlayerGateway player, SetupData.Checkpoint point) {
        if (!player.dimension().equals(point.dimension)) {
            return Tr.t("%s: in another dimension (%s)", checkpointName(point), point.dimension);
        }
        double dx = point.x - player.x(), dy = point.y - player.y(), dz = point.z - player.z();
        long blocks = Math.round(Math.sqrt(sq(dx, dy, dz)));
        String where;
        if (dx * dx + dz * dz <= 9) {
            where = dy > 0 ? Tr.t("above you") : Tr.t("below you");
        } else {
            double turn = Math.toDegrees(Math.atan2(-dx, dz)) - player.yaw();
            where = Tr.t(TURNS[Math.floorMod(Math.round(turn / 45.0), 8)]);
        }
        return Tr.t("%s: %s blocks %s", checkpointName(point), blocks, where);
    }

    private static String checkpointName(SetupData.Checkpoint point) {
        return point.name == null || point.name.isBlank() ? point.id : point.name;
    }

    /** Name and coordinates of a checkpoint, so a message about it says where to go. */
    private String checkpointPlace(Object id) {
        return ctx.setup().read().checkpoints.stream()
                .filter(c -> c.id.equals(id) && c.isPlaced()).findFirst()
                .map(c -> checkpointName(c) + " (" + Math.round(Math.floor(c.x)) + ", "
                        + Math.round(Math.floor(c.y)) + ", " + Math.round(Math.floor(c.z)) + ")")
                .orElse(String.valueOf(id));
    }

    /**
     * FUN-5: a checkpoint is a beat — registering presence also surfaces the
     * local picture: open incidents near the point, active BOLOs, and BOLO
     * subjects currently online nearby. Read-only; nothing here is a chore.
     */
    private void tellBeatContext(PlayerGateway player, SetupData.Checkpoint point) {
        final double radiusSq = 48.0 * 48.0;
        long now = now();
        java.util.List<String> nearby = new java.util.ArrayList<>();
        int openElsewhere = 0;
        for (var incident : ctx.incidents().read().incidents) {
            if (incident == null || (incident.status != com.dwurdy.straja.domain.model.IncidentStatus.OPEN
                    && incident.status != com.dwurdy.straja.domain.model.IncidentStatus.ASSIGNED)) continue;
            if (incident.expiresAt > 0 && incident.expiresAt <= now) continue;
            boolean near = point.dimension.equals(incident.dimension)
                    && sq(player.x() - incident.x, player.y() - incident.y, player.z() - incident.z) <= radiusSq;
            if (near) nearby.add(incident.id + " " + incident.title);
            else openElsewhere++;
        }
        var bolos = ctx.bolos().read();
        java.util.List<String> wantedNearby = new java.util.ArrayList<>();
        int activeBolos = 0;
        if (bolos != null) {
            for (var bolo : bolos.ensureRecords()) {
                if (bolo == null || bolo.status != com.dwurdy.straja.domain.model.BoloStatus.ACTIVE
                        || (bolo.expiresAt > 0 && bolo.expiresAt <= now)) continue;
                activeBolos++;
                for (PlayerGateway online : ctx.server().onlinePlayers()) {
                    if (online.uuid() == null || !online.uuid().toString().equalsIgnoreCase(bolo.subjectUuid)) continue;
                    if (point.dimension.equals(online.dimension())
                            && sq(player.x() - online.x(), player.y() - online.y(), player.z() - online.z()) <= radiusSq) {
                        wantedNearby.add(bolo.subjectName + " (" + bolo.id + ")");
                    }
                    break;
                }
            }
        }
        if (nearby.isEmpty() && openElsewhere == 0 && activeBolos == 0) {
            player.tell(Tr.t("The sector is quiet: nothing active."));
            return;
        }
        if (!nearby.isEmpty())
            player.tell(Tr.t("In the area: %s", String.join("; ", nearby.subList(0, Math.min(3, nearby.size())))));
        if (openElsewhere > 0)
            player.tell(Tr.t("%s more active incidents in other sectors.", openElsewhere));
        if (activeBolos > 0)
            player.tell(Tr.t("%s active BOLOs.", activeBolos));
        for (String who : wantedNearby) player.tell(Tr.t("[BOLO] %s was reported nearby.", who));
    }

    private static double sq(double dx, double dy, double dz) { return dx * dx + dy * dy + dz * dz; }

    private boolean atCheckpoint(PlayerGateway player, SetupData.Checkpoint point) {
        if (!point.isPlaced() || !player.dimension().equals(point.dimension)) return false;
        double dx = player.x() - point.x, dy = player.y() - point.y, dz = player.z() - point.z;
        return dx * dx + dy * dy + dz * dz <= 9; // 3-block radius, same as reference
    }

    /**
     * Trades work shift (announced part-time pay): an hourly paid presence
     * for the professional track — no route, no checkpoints, but the same
     * movement-gated accrual as a patrol, so an AFK tradesman stops earning
     * exactly like an AFK soldier. Starts anywhere; the Comisar gate is the
     * PROFESSIONAL_JOBS capability the personnel record carries.
     */
    public void startWorkShift(PlayerGateway player) {
        GuardState state = players.state(player);
        if (!players.hasCapability(player, com.dwurdy.straja.domain.model.Capability.PROFESSIONAL_JOBS)) {
            player.refuse("straja.duty.work_blocked", "straja.remedy.ask_commissioner");
            return;
        }
        if (state.resignationPending) { refuseCore(player, "resignation_pending"); return; }
        if (state.resigned) { refuseCore(player, "resigned"); return; }
        if (state.fired) { refuseCore(player, "fired"); return; }
        if (state.suspended) { refuseCore(player, "suspended"); return; }
        Result result = DutyEngine.startWorkDuty(state, now());
        if (applyCoreResult(player, state, result)) {
            captureDutyFaction(player, state);
            players.save(player.uuid(), state);
            audit.record(AuditActions.DUTY_START, player.name(), player.uuid().toString(),
                    player.name(), player.uuid().toString(), AuditResults.SUCCESS, "work_shift");
            player.tell(Tr.t("Work shift started. You are paid by the hour as a Straja tradesperson; end it with "
                    + "/straja stop or at the Secretary."));
        }
    }

    public void stopDuty(PlayerGateway player) {
        GuardState state = players.state(player);
        boolean workShift = state.duty && "WORK".equals(state.mode);
        if (!workShift && !players.hasCapability(player, com.dwurdy.straja.domain.model.Capability.ROUTINE_PATROL)) {
            player.refuse("straja.duty.patrol_blocked", "straja.remedy.ask_commissioner");
            return;
        }
        if (workShift && !players.hasCapability(player, com.dwurdy.straja.domain.model.Capability.PROFESSIONAL_JOBS)) {
            player.refuse("straja.duty.work_blocked", "straja.remedy.ask_commissioner");
            return;
        }
        if (!workShift && !players.permissionLevel(player, state).atLeast(PermissionLevel.GUARD)) {
            player.refuse("straja.duty.stop_rank", "straja.remedy.duty");
            return;
        }
        if (!state.duty) {
            player.refuse("straja.duty.not_on_duty", "straja.remedy.duty");
            return;
        }
        if (!"FREE".equals(state.mode) && !workShift && !DutyEngine.freeBeat(ctx.policies()) && !nearSecretary(player)) {
            player.refuse("straja.duty.end_at_secretary", "straja.remedy.secretary");
            return;
        }
        markDutyActivity(player, state, now());
        Result result = DutyEngine.endDuty(state, "voluntary_stop", now(), salaryFor(player, state), ctx.policies());
        if (applyCoreResult(player, state, result)) {
            audit.record(AuditActions.DUTY_STOP, player.name(), player.uuid().toString(),
                    player.name(), player.uuid().toString(), AuditResults.SUCCESS, "voluntary_stop");
        }
    }

    /**
     * Login recovery: closes a duty left active by a previous runtime boot,
     * then stamps the current boot id so a relogin inside the same runtime
     * keeps an active duty.
     */
    @Override
    public void recoverOnLogin(PlayerGateway player) {
        if (player == null || player.uuid() == null) return;
        GuardState state = players.state(player.uuid());
        closeDutyAfterRestart(player, state, bootId.get());
        state.runtimeBootId = bootId.get();
        // Shift pause/resume: a disconnect freezes the shift AND the wage
        // clock — it restarts at rejoin, so time away pays nothing on
        // either outcome below.
        Long loggedOut = state.lastLogoutAt;
        state.lastLogoutAt = null;
        if (state.duty && loggedOut != null) {
            state.lastAccrualAt = now();
            state.lastDutyActivityAt = now();
            state.lastDutyActivityX = player.x();
            state.lastDutyActivityY = player.y();
            state.lastDutyActivityZ = player.z();
            state.salaryActivityPaused = false;
        }
        players.save(player.uuid(), state);
        long autoEndMs = Math.max(0, ctx.policies().dutyAutoEndOfflineMinutes) * 60_000L;
        if (state.duty && loggedOut != null && autoEndMs > 0 && now() - loggedOut > autoEndMs) {
            // endDuty accrues once more at the given timestamp. Offline time
            // is a pause, not grace — clamp to the logout moment so the gap
            // pays nothing (paused ticks already advanced lastAccrualAt to
            // the last paid-through point; this settles only the unticked
            // online tail).
            var result = DutyEngine.endDuty(state, "offline_auto_end",
                    Math.min(now(), loggedOut),
                    salaryFor(player, state), ctx.policies());
            restoreDutyFaction(player, state);
            players.save(player.uuid(), state);
            notifyEvents(player, result.events());
            audit.record(AuditActions.DUTY_STOP, player.name(), player.uuid().toString(),
                    player.name(), player.uuid().toString(), AuditResults.SUCCESS, "offline_auto_end");
            player.tell(Tr.t("The shift ended automatically: you were away for more than %s minutes. Your accrued "
                    + "salary can still be collected.", ctx.policies().dutyAutoEndOfflineMinutes));
        }
        // Announced weekly minimum: a login is the activity stamp.
        if (v2PersonnelService != null) {
            v2PersonnelService.noteActivity(player.uuid().toString(), now());
        }
    }

    /** Logout stamp consumed by {@link #recoverOnLogin}. */
    @Override
    public void noteLogout(PlayerGateway player) {
        if (player == null || player.uuid() == null) return;
        GuardState state = players.state(player.uuid());
        if (!state.duty) return;
        state.lastLogoutAt = now();
        players.save(player.uuid(), state);
    }

    /** Chat is presence on an RP server: speaking on duty closes the AFK gap. */
    @Override
    public void noteChat(PlayerGateway player) {
        if (player == null || player.uuid() == null) return;
        GuardState state = players.state(player.uuid());
        if (!state.duty || "FREE".equals(state.mode)) return;
        markDutyActivity(player, state, now());
        players.save(player.uuid(), state);
    }

    /** Ends a stale active duty left over from before a server restart. */
    public boolean closeDutyAfterRestart(PlayerGateway player, GuardState state, String bootId) {
        if (!state.duty || bootId.equals(state.runtimeBootId)) return false;
        state.duty = false;
        state.mode = "OFF_DUTY";
        state.patrolState = "OFF";
        state.waitingUntil = null;
        state.deadlineAt = null;
        state.lastAccrualAt = null;
        state.lastDutyActivityAt = null;
        state.lastDutyActivityX = null;
        state.lastDutyActivityY = null;
        state.lastDutyActivityZ = null;
        state.salaryActivityPaused = false;
        state.responseCreditUntil = null;
        state.lastEndReason = "server_restart";
        restoreDutyFaction(player, state);
        players.save(player.uuid(), state);
        player.refuse("straja.duty.restart_closed", "straja.remedy.duty");
        return true;
    }

    // ------------------------------------------------------------ special duty

    public void specialStart(PlayerGateway actor, PlayerGateway target) {
        GuardState targetState = players.state(target);
        if (!canAuthorize(actor, "special_duty", target.name(), targetState.rank)) {
            actor.refuse("straja.duty.special_auth", "straja.remedy.ask_commissioner");
            return;
        }
        if (!operational(targetState)) {
            actor.refuse("straja.duty.target_not_guard", "straja.remedy.fix_retry");
            return;
        }
        Result result = DutyEngine.startSpecial(targetState, actor.name(), now(), salaryFor(target, targetState), ctx.policies());
        if (applyCoreResult(target, targetState, result)) {
            actor.tell(Tr.t("Special Duty started for %s.", target.name()));
        }
    }

    public void specialResume(PlayerGateway actor, PlayerGateway target) {
        GuardState targetState = players.state(target);
        if (!canAuthorize(actor, "resume_special", target.name(), targetState.rank)) {
            actor.refuse("straja.duty.sd_resume_auth", "straja.remedy.ask_commissioner");
            return;
        }
        if (!operational(targetState)) {
            actor.refuse("straja.duty.target_not_guard", "straja.remedy.fix_retry");
            return;
        }
        Result result = DutyEngine.resumeSpecial(targetState, now(), salaryFor(target, targetState), ctx.policies());
        if (applyCoreResult(target, targetState, result)) {
            actor.tell(Tr.t("The patrol of %s was resumed.", target.name()));
        }
    }

    public void specialComplete(PlayerGateway actor, PlayerGateway target) {
        GuardState targetState = players.state(target);
        if (!canAuthorize(actor, "complete_special", target.name(), targetState.rank)) {
            actor.refuse("straja.duty.sd_close_auth", "straja.remedy.ask_commissioner");
            return;
        }
        if (!operational(targetState)) {
            actor.refuse("straja.duty.target_not_guard", "straja.remedy.fix_retry");
            return;
        }
        Result result = DutyEngine.completeSpecial(targetState, now(), salaryFor(target, targetState), ctx.policies());
        if (applyCoreResult(target, targetState, result)) {
            actor.tell(Tr.t("The Special Duty of %s was closed.", target.name()));
        }
    }

    // ------------------------------------------------------------ resignation

    public void resign(PlayerGateway player, String confirmation) {
        GuardState state = players.state(player);
        String normalized = confirmation == null ? "" : confirmation.trim().toLowerCase(java.util.Locale.ROOT);
        if (state.resigned) {
            player.refuse("straja.duty.err.already_resigned", "straja.remedy.status");
            return;
        }
        if (normalized.equals("anuleaza") || normalized.equals("cancel")) {
            Result cancelled = DutyEngine.cancelResignation(state);
            if (!cancelled.ok()) player.refuse("straja.duty.err.resignation_not_pending", "straja.remedy.secretary");
            else {
                players.save(player.uuid(), state);
                audit.record(AuditActions.RESIGNATION_CANCEL, player.name(), player.uuid().toString(),
                        player.name(), player.uuid().toString(), AuditResults.SUCCESS, "cancelled");
                player.tell(Tr.t("The resignation request was canceled."));
            }
            return;
        }
        if (!state.resignationPending) {
            if (state.duty) {
                DutyEngine.endDuty(state, "resignation_notice", now(), salaryFor(player, state), ctx.policies());
                restoreDutyFaction(player, state);
            }
            Result started = DutyEngine.beginResignation(state, now(), ctx.policies().resignationNoticeMinutes);
            if (!started.ok()) {
                refuseCore(player, started.code());
                return;
            }
            players.save(player.uuid(), state);
            fireStatusChange(player, Tr.t("resignation notice"));
            audit.record(AuditActions.RESIGNATION_START, player.name(), player.uuid().toString(),
                    player.name(), player.uuid().toString(), AuditResults.SUCCESS, "notice_started");
            player.tell(Tr.t("Your resignation notice runs for %s minutes. You keep your room for that time so "
                    + "you can pack your things. When it ends, sign with the Commissioner or ask to cancel.", ctx.policies().resignationNoticeMinutes));
            return;
        }
        if (!normalized.equals("confirm")) {
            player.tell(Tr.t("Your resignation is pending. Time left: %s. Confirm with the Commissioner or ask to "
                    + "cancel.", prettyTime(state.resignationDeadlineAt)));
            return;
        }
        long cooldownMs = ctx.policies().resignationCooldownDays * 24L * 60 * 60 * 1000;
        Result completed = DutyEngine.completeResignation(state, now(), cooldownMs);
        if (!completed.ok()) {
            refuseCore(player, completed.code());
            return;
        }
        players.save(player.uuid(), state);
        fireStatusChange(player, Tr.t("resignation signed"));
        audit.record(AuditActions.RESIGNATION_COMPLETE, player.name(), player.uuid().toString(),
                player.name(), player.uuid().toString(), AuditResults.SUCCESS, "completed");
        player.tell(Tr.t("Resignation signed. Your room was freed and the cooldown is %s days. Your accrued "
                + "balance stays available.", ctx.policies().resignationCooldownDays));
    }

    @Override
    public void beginResignation(PlayerGateway player) {
        resign(player, null);
    }

    @Override
    public void confirmResignation(PlayerGateway player) {
        resign(player, "confirm");
    }

    @Override
    public void cancelResignation(PlayerGateway player) {
        resign(player, "cancel");
    }

    public void rejoin(PlayerGateway player) {
        GuardState state = players.state(player);
        if (!state.resigned) {
            player.refuse("straja.duty.no_resignation_active", "straja.remedy.secretary");
            return;
        }
        if (state.rejoinAvailableAt != null && state.rejoinAvailableAt > now()) {
            player.refuse("straja.duty.return_cooldown", "straja.remedy.wait", prettyTime(state.rejoinAvailableAt));
            return;
        }
        int candidate = state.formerRank != null && state.formerRank >= Rank.TRAINEE.level()
                ? state.formerRank : Rank.TRAINEE.level();
        int restored = Math.min(candidate, Rank.LIEUTENANT.level());
        state.rank = restored;
        state.resigned = false;
        state.resignedAt = null;
        state.rejoinAvailableAt = null;
        state.formerRank = null;
        state.resignationPending = false;
        state.resignationDeadlineAt = null;
        state.resignationRank = null;
        state.invited = true;
        state.fired = false;
        state.suspended = false;
        state.quizPassed = true;
        state.applicationState = "AUTHORIZED";
        state.quizIndex = ctx.policies().quiz.size();
        players.save(player.uuid(), state);
        audit.record(AuditActions.REJOIN, player.name(), player.uuid().toString(),
                player.name(), player.uuid().toString(), AuditResults.SUCCESS, "rejoined");
        roomAutoAssign.onPromotedToGuard(player);
        player.tell(Tr.t("Return approved automatically: %s. Officers come back as Lieutenant at most.",
                ctx.policies().rankName(restored)));
    }

    // ------------------------------------------------------------ economy/equipment

    /**
     * Moves the earned salary into the durable payout queue and returns the
     * amount moved. The balance and the entitlement never hold the same money,
     * so a payout that is retried later cannot pay it twice.
     */
    public long bankSalary(UUID playerId) {
        GuardState state = players.state(playerId);
        if (v2SettlementService == null || salaryLocked(state)) return 0;
        if (state.unpaidSalary <= 0 && state.salaryPayoutId == null) return 0;
        dropSupersededPayout(state);
        long amount = Math.max(0, state.unpaidSalary);
        if (amount > 0) {
            v2SettlementService.create(playerId.toString(),
                    com.dwurdy.straja.domain.model.Settlement.SettlementCategory.LEGACY_SALARY, amount,
                    "SALARY:" + playerId + ":" + ctx.ids().token(), "salary");
            state.unpaidSalary = 0;
            state.salaryPaymentStatus = "PENDING";
        }
        state.salaryPaymentError = null;
        state.salaryPayoutId = null;
        players.save(playerId, state);
        return amount;
    }

    /**
     * Versions before 1.0 kept the balance while its settlement waited. Void
     * that settlement, or take off what it already paid at a later login.
     */
    private void dropSupersededPayout(GuardState state) {
        if (state.salaryPayoutId == null || !"PENDING".equals(state.salaryPaymentStatus)) return;
        var old = v2SettlementService.find(state.salaryPayoutId);
        if (old == null) return;
        if (old.status == com.dwurdy.straja.domain.model.Settlement.SettlementStatus.PAID) {
            state.unpaidSalary = (int) Math.max(0, state.unpaidSalary - old.amount);
        } else {
            v2SettlementService.voidSettlement(old.settlementId, "superseded");
        }
    }

    /** An unconfirmed direct payout waits for a review before any new one. */
    private static boolean salaryLocked(GuardState state) {
        return "IN_PROGRESS".equals(state.salaryPaymentStatus) || "REVIEW".equals(state.salaryPaymentStatus);
    }

    private void payQueuedSalary(PlayerGateway player) {
        if (!ctx.currency().available()) {
            player.refuse("straja.duty.no_currency", "straja.remedy.ask_commissioner");
            return;
        }
        bankSalary(player.uuid());
        var payment = v2SettlementService.payAll(player.uuid().toString(), player);
        GuardState state = players.state(player);
        state.salaryPaymentStatus = payment.waiting() ? "PENDING" : payment.due() == 0 ? "NONE" : "PAID";
        players.save(player.uuid(), state);
        if (payment.due() == 0) player.refuse("straja.duty.no_salary", "straja.remedy.duty");
        else if (payment.review()) player.tell(Tr.t("The salary payment is on hold for the Commissioner's review."));
        else if (payment.waiting()) player.tell(Tr.t("The salary payment stays in the settlement queue."));
        else player.tell(Tr.t("Salary paid in physical coins."));
    }

    public void salary(PlayerGateway player) {
        GuardState state = players.state(player);
        if (v2SettlementService != null && !salaryLocked(state)) {
            payQueuedSalary(player);
            return;
        }
        int amount = Math.max(0, state.unpaidSalary);
        if (amount <= 0) {
            player.refuse("straja.duty.no_salary", "straja.remedy.duty");
            return;
        }
        if (!ctx.currency().available()) {
            player.refuse("straja.duty.no_currency", "straja.remedy.ask_commissioner");
            return;
        }
        String payoutId = state.salaryPayoutId != null ? state.salaryPayoutId
                : "salary:" + player.uuid() + ":window="
                        + (state.salaryWindowKey == null ? "legacy" : state.salaryWindowKey)
                        + ":amount=" + amount;
        if ("REVIEW".equals(state.salaryPaymentStatus)) {
            player.refuse("straja.duty.salary_locked", "straja.remedy.wait");
            return;
        }
        if ("IN_PROGRESS".equals(state.salaryPaymentStatus)) {
            // A previous attempt never reached a persisted outcome (crash between
            // the deposit and the state save). A surviving receipt proves the coins
            // were delivered; without one the attempt stays locked rather than
            // risking a second payout.
            if (ctx.currency().hasReceipt(player, payoutId)) {
                state.unpaidSalary = 0;
                state.salaryPaymentStatus = "PAID";
                state.salaryPaymentError = null;
                state.salaryPayoutId = null;
                players.save(player.uuid(), state);
                audit.record(AuditActions.SALARY_PAYOUT, player.name(), player.uuid().toString(),
                        player.name(), player.uuid().toString(), AuditResults.SUCCESS, "recovered_receipt");
                player.tell(Tr.t("Salary paid in physical coins."));
            } else {
                state.salaryPaymentStatus = "REVIEW";
                state.salaryPaymentError = "unconfirmed_previous_attempt";
                players.save(player.uuid(), state);
                audit.record(AuditActions.SALARY_PAYOUT, player.name(), player.uuid().toString(),
                        player.name(), player.uuid().toString(), AuditResults.FAILED, "unconfirmed_previous_attempt");
                player.refuse("straja.duty.payment_unconfirmed", "straja.remedy.ask_commissioner");
            }
            return;
        }
        state.salaryPayoutId = payoutId;
        state.salaryPaymentStatus = "IN_PROGRESS";
        players.save(player.uuid(), state);

        CurrencyProvider.Deposit payout = ctx.currency().deposit(player, amount, payoutId);
        if (!payout.ok()) {
            state.salaryPaymentStatus = payout.delivered() > 0 ? "REVIEW" : "PENDING";
            state.salaryPaymentError = payout.error() == null ? "delivery_failed" : payout.error();
            state.salaryDeliveredDenominations = payout.delivered();
            players.save(player.uuid(), state);
            player.tell(payout.delivered() > 0
                    ? Tr.t("The salary was only partly delivered; the payment is on hold for review.")
                    : Tr.t("The payment could not be prepared. Your balance was kept."));
            return;
        }
        boolean recovered = ctx.currency().hasReceipt(player, payoutId);
        state.unpaidSalary = 0;
        state.salaryPaymentStatus = "PAID";
        state.salaryPaymentError = null;
        state.salaryPayoutId = null;
        state.salaryDeliveredDenominations = payout.delivered();
        players.save(player.uuid(), state);
        audit.record(AuditActions.SALARY_PAYOUT, player.name(), player.uuid().toString(),
                player.name(), player.uuid().toString(), AuditResults.SUCCESS, recovered ? "recovered_receipt" : "paid");
        player.tell(Tr.t("Salary paid in physical coins."));
    }

    public void coins(PlayerGateway player) {
        int balance = ctx.currency().available() ? ctx.currency().balanceOf(player) : 0;
        player.tell(Tr.t("Coins in inventory: %s (Straja balance: %s).", balance,
                players.state(player).unpaidSalary));
    }

    public void food(PlayerGateway player) {
        GuardState state = players.state(player);
        if (!players.permissionLevel(player, state).atLeast(PermissionLevel.GUARD)) {
            player.refuse("straja.duty.food_rank", "straja.remedy.duty");
            return;
        }
        if (state.rank < Rank.TRAINEE.level()) {
            player.refuse("straja.duty.food_rank", "straja.remedy.instructor");
            return;
        }
        if (!state.duty) {
            player.refuse("straja.duty.food_duty", "straja.remedy.duty");
            return;
        }
        if (state.foodReadyAt != null && state.foodReadyAt > now()) {
            player.refuse("straja.duty.food_cooldown", "straja.remedy.wait", prettyTime(state.foodReadyAt));
            return;
        }
        if (!player.giveVerified(ItemSpec.of(ctx.policies().foodItem, ctx.policies().foodAmount))) {
            player.refuse("straja.duty.food_full", "straja.remedy.retry");
            return;
        }
        state.foodReadyAt = now() + ctx.policies().foodCooldownMinutes * DutyEngine.MINUTE_MS;
        players.save(player.uuid(), state);
        audit.record(AuditActions.FOOD_CLAIM, player.name(), player.uuid().toString(),
                player.name(), player.uuid().toString(), AuditResults.SUCCESS, "claimed");
        player.tell(Tr.t("You received %s bread.", ctx.policies().foodAmount));
    }

    public void kit(PlayerGateway player) {
        GuardState state = players.state(player);
        if (state.rank < Rank.TRAINEE.level()) {
            player.refuse("straja.duty.kit_rank", "straja.remedy.instructor");
            return;
        }
        if (state.kitClaimedRank >= state.rank) {
            player.refuse("straja.duty.kit_claimed", "straja.remedy.wait");
            return;
        }
        if (equipment.giveKit(player, state)) {
            audit.record(AuditActions.KIT_CLAIM, player.name(), player.uuid().toString(),
                    player.name(), player.uuid().toString(), AuditResults.SUCCESS,
                    Rank.of(state.rank).name());
        }
    }

    /**
     * EQ-006: manual merit docking. The Comisar docks requisition points
     * (spendable merit); promotion service blocks stay separate and are only
     * docked by demotion. Values clamp at zero and are audited.
     */
    public boolean meritDock(PlayerGateway actor, PlayerGateway target, int points) {
        if (!players.isCommissioner(actor)) {
            actor.refuse("straja.duty.requisition_commissioner", "straja.remedy.ask_commissioner");
            return false;
        }
        if (points <= 0) {
            actor.refuse("straja.duty.amount_invalid", "straja.remedy.fix_retry");
            return false;
        }
        GuardState state = players.state(target);
        long docked = Math.min(points, state.requisitionPoints);
        state.requisitionPoints -= docked;
        players.save(target.uuid(), state);
        audit.record(AuditActions.MERIT_DOCK, actor.name(), actor.uuid().toString(),
                target.name(), target.uuid().toString(), AuditResults.SUCCESS,
                Tr.t("requisition-%s (%s left)", docked, state.requisitionPoints));
        target.tell(Tr.t("The Commissioner took %s requisition points from you. Balance: %s.", docked,
                state.requisitionPoints));
        actor.tell(Tr.t("%s: -%s requisition points (balance %s).", target.name(), docked,
                state.requisitionPoints));
        return true;
    }

    /** Read-only merit balance for {@code /straja merit} and status surfaces. */
    public void showMerit(PlayerGateway player) {
        GuardState state = players.state(player);
        player.tell(Tr.t("Service points (promotion): %s | requisition points (spent at the Armorer): %s.", state.serviceBlocks, state.requisitionPoints));
    }

    // ------------------------------------------------------------ setup

    public void setCheckpoint(PlayerGateway player, String id) {
        setCheckpointAt(player, id, player.dimension(), player.x(), player.y(), player.z());
    }

    /** Same checkpoint write as {@link #setCheckpoint}, at an explicit position (admin tools). */
    public void setCheckpointAt(PlayerGateway player, String id, String dimension,
                                double x, double y, double z) {
        if (!players.isCommissioner(player)) {
            player.refuse("straja.duty.checkpoints_commissioner", "straja.remedy.ask_commissioner");
            return;
        }
        SetupData setup = ctx.setup().read();
        var point = setup.checkpoints.stream().filter(c -> c.id.equals(id)).findFirst().orElse(null);
        if (point == null) {
            player.refuse("straja.duty.checkpoint_unknown", "straja.remedy.fix_retry");
            return;
        }
        point.dimension = dimension;
        point.x = Math.floor(x);
        point.y = Math.floor(y);
        point.z = Math.floor(z);
        ctx.setup().write(setup);
        player.tell(Tr.t("%s saved at %s, %s, %s (%s).", id, point.x.intValue(), point.y.intValue(),
                point.z.intValue(), point.dimension));
    }

    /**
     * PAT-001: canonical add for patrol route slots. Returns the new
     * checkpoint id on success, {@code null} on refusal (limit reached or no
     * authority). The patrol wand converges on this path.
     */
    public String addCheckpoint(PlayerGateway player) {
        if (!players.isCommissioner(player)) {
            player.refuse("straja.duty.checkpoints_commissioner", "straja.remedy.ask_commissioner");
            return null;
        }
        SetupData setup = ctx.setup().read();
        int max = Math.max(1, ctx.policies().patrolMaxCheckpoints);
        if (setup.checkpoints.size() >= max) {
            player.refuse("straja.duty.checkpoint_limit", "straja.remedy.fix_retry", max);
            return null;
        }
        String id = setup.nextCheckpointId();
        setup.checkpoints.add(SetupData.newCheckpoint(id));
        ctx.setup().write(setup);
        player.tell(Tr.t("New checkpoint: %s (total %s). Mark its position with /straja set-checkpoint %s.", id,
                setup.checkpoints.size(), id));
        return id;
    }

    /**
     * PAT-001: canonical remove for patrol route slots. Removing a slot also
     * drops its mission-time override; remaining slots keep their order.
     */
    public boolean removeCheckpoint(PlayerGateway player, String id) {
        if (!players.isCommissioner(player)) {
            player.refuse("straja.duty.checkpoints_commissioner", "straja.remedy.ask_commissioner");
            return false;
        }
        SetupData setup = ctx.setup().read();
        boolean removed = setup.checkpoints.removeIf(c -> c.id.equals(id));
        if (!removed) {
            player.refuse("straja.duty.checkpoint_unknown_arg", "straja.remedy.fix_retry", id);
            return false;
        }
        setup.missionMinutes.remove(id);
        ctx.setup().write(setup);
        player.tell(Tr.t("%s removed. The route now has %s checkpoints.", id, setup.checkpoints.size()));
        return true;
    }

    /**
     * PAT-001: canonical whole-route replace — the patrol wand and any future
     * surface converge here. Rebuilds the checkpoint list as
     * {@code checkpoint_1..N} at the given positions and drops mission-time
     * overrides for removed slots.
     */
    public boolean definePatrolRoute(PlayerGateway player, String dimension, List<double[]> points) {
        if (!players.isCommissioner(player)) {
            player.refuse("straja.duty.checkpoints_commissioner", "straja.remedy.ask_commissioner");
            return false;
        }
        int min = Math.max(1, ctx.policies().patrolMinCheckpoints);
        int max = Math.max(1, ctx.policies().patrolMaxCheckpoints);
        int n = points == null ? 0 : points.size();
        if (n < min || n > max) {
            player.refuse("straja.duty.route_range", "straja.remedy.fix_retry", min, max, n);
            return false;
        }
        SetupData setup = ctx.setup().read();
        setup.checkpoints.clear();
        for (int i = 0; i < n; i++) {
            var point = SetupData.newCheckpoint("checkpoint_" + (i + 1));
            point.dimension = dimension;
            point.x = Math.floor(points.get(i)[0]);
            point.y = Math.floor(points.get(i)[1]);
            point.z = Math.floor(points.get(i)[2]);
            setup.checkpoints.add(point);
        }
        setup.missionMinutes.keySet().retainAll(
                setup.checkpoints.stream().map(c -> c.id).collect(java.util.stream.Collectors.toSet()));
        ctx.setup().write(setup);
        player.tell(Tr.t("The patrol route was saved (%s checkpoints).", n));
        return true;
    }

    public void setMissionTime(PlayerGateway player, String id, int minutes) {
        GuardState state = players.state(player);
        if (!players.permissionLevel(player, state).atLeast(PermissionLevel.LIEUTENANT)) {
            player.refuse("straja.duty.mission_time_rank", "straja.remedy.ask_commissioner");
            return;
        }
        SetupData setup = ctx.setup().read();
        var point = setup.checkpoints.stream().filter(c -> c.id.equals(id)).findFirst().orElse(null);
        if (point == null || minutes < ctx.policies().missionMinMinutes || minutes > ctx.policies().missionMaxMinutes) {
            player.refuse("straja.duty.checkpoint_invalid", "straja.remedy.fix_retry", ctx.policies().missionMinMinutes, ctx.policies().missionMaxMinutes);
            return;
        }
        setup.missionMinutes.put(id, minutes);
        ctx.setup().write(setup);
        player.tell(Tr.t("%s now has a mission time of %s minutes.", id, minutes));
    }

    public void setLocation(PlayerGateway player, String name) {
        if (!players.isCommissioner(player)) {
            player.refuse("straja.duty.locations_commissioner", "straja.remedy.ask_commissioner");
            return;
        }
        Map<String, String> aliases = new java.util.LinkedHashMap<>();
        aliases.put("reports", "reportsLectern");
        aliases.put("raport", "reportsLectern");
        aliases.put("mailbox", "commissionerMailbox");
        aliases.put("office", "commissionerOffice");
        aliases.put("receptionist", "receptionist");
        aliases.put("reception", "receptionist");
        aliases.put("secretary", "secretary");
        aliases.put("secretara", "secretary");
        // Legacy location aliases resolve to the physical Instructor, which
        // now also owns recruitment and the admission exam.
        aliases.put("recruiter", "trainer");
        aliases.put("recrutor", "trainer");
        aliases.put("prison-release", "prisonRelease");
        aliases.put("release", "prisonRelease");
        aliases.put("infirmary", "infirmary");
        aliases.put("infirmerie", "infirmary");
        aliases.put("trainer", "trainer");
        aliases.put("instructor", "trainer");
        aliases.put("armorer", "armorer");
        aliases.put("armourer", "armorer");
        aliases.put("armurier", "armorer");
        aliases.put("armuriera", "armorer");
        aliases.put("hq", "hq");
        aliases.put("sediu", "hq");
        String key = aliases.get(name == null ? "" : name.trim().toLowerCase(java.util.Locale.ROOT));
        if (key == null) {
            player.refuse("straja.admin.location_unknown", "straja.remedy.fix_retry");
            return;
        }
        stampLocation(player, key, player.dimension(), player.x(), player.y(), player.z());
    }

    /**
     * Same location write as {@link #setLocation}, at an explicit position and
     * with a canonical {@link SetupData#LOCATION_KEYS} key (admin tools).
     */
    public void stampLocation(PlayerGateway player, String key, String dimension,
                              double x, double y, double z) {
        if (!players.isCommissioner(player)) {
            player.refuse("straja.duty.locations_commissioner", "straja.remedy.ask_commissioner");
            return;
        }
        if (java.util.Arrays.asList(SetupData.LOCATION_KEYS).indexOf(key) < 0) {
            player.refuse("straja.admin.location_unknown", "straja.remedy.fix_retry");
            return;
        }
        SetupData setup = ctx.setup().read();
        var location = new SetupData.Location();
        location.dimension = dimension;
        location.x = Math.floor(x);
        location.y = Math.floor(y);
        location.z = Math.floor(z);
        setup.locations.put(key, location);
        ctx.setup().write(setup);
        player.tell(Tr.t("%s saved at %s, %s, %s.", key, (int) location.x, (int) location.y,
                (int) location.z));
    }

    public void showSetup(PlayerGateway player, SetupChecklist.Probes probes) {
        SetupData setup = ctx.setup().read();
        var registry = ctx.npcs().read();
        var missingLocations = SetupChecklist.missingLocations(setup);
        var missingPoints = SetupChecklist.unplacedCheckpoints(setup);
        var missingNpcs = SetupChecklist.missingNpcRoles(registry, NpcAdminService.ROLE_ORDER);
        boolean commissioner = SetupChecklist.commissionerAppointed(probes);
        player.tell(Tr.t("%sSetup checklist:", Text.STRAJA_PREFIX));
        player.tell(Tr.t("%s Commissioner: %s", check(commissioner), (commissioner
                        ? commissionerLabel(probes,
                                v2PersonnelService == null ? null : v2PersonnelService.commissioner())
                                + (players.isCommissioner(player) ? Tr.t(" (you)") : "")
                        : Tr.t("not set: /straja setup commissioner <player>"))));
        player.tell(Tr.t("%s Admin locations: %s/%s%s", check(missingLocations.isEmpty()),
                (SetupData.LOCATION_KEYS.length - missingLocations.size()), SetupData.LOCATION_KEYS.length,
                (missingLocations.isEmpty() ? "" : Tr.t(", missing: %s", String.join(", ", missingLocations)))));
        player.tell(Tr.t("%s Patrol checkpoints: %s/%s%s", check(missingPoints.isEmpty()),
                (setup.checkpoints.size() - missingPoints.size()), setup.checkpoints.size(),
                (missingPoints.isEmpty() ? "" : Tr.t(", missing: %s", String.join(", ", missingPoints)))));
        player.tell(Tr.t("%s NPCs: %s/%s%s", check(missingNpcs.isEmpty()),
                (NpcAdminService.ROLE_ORDER.size() - missingNpcs.size()), NpcAdminService.ROLE_ORDER.size(),
                (missingNpcs.isEmpty() ? "" : Tr.t(", missing: %s", String.join(", ", missingNpcs)))));
        player.tell(Tr.t("%s Detention cells: %s%s", check(SetupChecklist.prisonCellsConfigured(probes)),
                probes.prisonCells(),
                (probes.prisonCells() > 0 ? "" : Tr.t(", mark the corners with prison_marker"))));
        boolean currency = SetupChecklist.currencyConfigured(probes);
        player.tell(Tr.t("%s Economy (coin items): %s", check(currency), (currency
                        ? Tr.t("%s tiers", probes.policies().coinItemIds.size())
                        : Tr.t("not configured: coinItemIds in straja-server.toml"))));
        player.tell(Tr.t("%s Stations: %s", check(SetupChecklist.stationsReady(probes)), (probes.stationErrors().isEmpty()
                        ? Tr.t("fallback chain valid")
                        : Tr.t("errors: %s", String.join(", ", probes.stationErrors())))));
        String next = SetupChecklist.nextStep(setup, registry, NpcAdminService.ROLE_ORDER, probes);
        player.tell(next == null
                ? Tr.t("Setup complete: confirm it with /straja setup verify. Fine-tune the points with "
                        + "/straja set-location / set-checkpoint.")
                : Tr.t("Next step: %s", next));
    }

    /**
     * Read-only post-install smoke: re-checks the full checklist, the station
     * fallback chain and the doctor consistency report, then prints one
     * honest ready/not-ready verdict.
     */
    public void showSetupVerify(PlayerGateway player, SetupChecklist.Probes probes,
                                java.util.List<String> consistencyIssues) {
        SetupData setup = ctx.setup().read();
        var registry = ctx.npcs().read();
        boolean complete = SetupChecklist.isComplete(setup, registry, NpcAdminService.ROLE_ORDER, probes);
        var issues = consistencyIssues == null ? java.util.List.<String>of() : consistencyIssues;
        player.tell(Tr.t("%sPost-install check (read-only):", Text.STRAJA_PREFIX));
        player.tell(Tr.t("%s Setup checklist: %s", check(complete), (complete
                ? Tr.t("complete")
                : Tr.t("incomplete: %s",
                        SetupChecklist.nextStep(setup, registry, NpcAdminService.ROLE_ORDER, probes)))));
        player.tell(Tr.t("%s Station check: %s", check(probes.stationErrors().isEmpty()),
                (probes.stationErrors().isEmpty() ? "OK" : String.join(", ", probes.stationErrors()))));
        player.tell(Tr.t("%s Consistency (doctor): %s", check(issues.isEmpty()),
                (issues.isEmpty() ? "OK" : Tr.t("%s problems: %s", issues.size(), issues.get(0)))));
        player.tell(complete && issues.isEmpty()
                ? Tr.t("The installation works: ready for players.")
                : Tr.t("The installation is NOT ready; fix the items marked with ✗ in /straja setup."));
    }

    /**
     * Data-first commissioner selection ({@code /straja setup commissioner}):
     * appoints the target's V2 record to COMMISSIONER and clears the same
     * appointment on everyone else, so one Comisar holds the seal at a time.
     * Ops may run the cold start; afterwards the sitting Comisar can hand
     * the role over. The appointment lives in the personnel store — it is
     * the authoritative selection, no TOML edit or restart required.
     */
    public void setupCommissioner(PlayerGateway actor, String targetArg) {
        if (!players.isCommissioner(actor) && !actor.isOp()) {
            actor.refuse("straja.cmd.commissioner_op", "straja.remedy.ask_commissioner");
            return;
        }
        if (v2PersonnelService == null) {
            actor.refuse("straja.cmd.personnel_off", "straja.remedy.enable_v2");
            return;
        }
        String subjectUuid = resolveSubjectUuid(targetArg);
        if (subjectUuid == null) {
            actor.refuse("straja.cmd.unknown_target", "straja.remedy.fix_retry");
            return;
        }
        long now = now();
        var existing = v2PersonnelService.find(subjectUuid);
        boolean reshaped = existing != null
                && (existing.careerGrade != com.dwurdy.straja.domain.model.CareerGrade.OFFICER_COLONEL
                        || existing.careerTrack != com.dwurdy.straja.domain.model.CareerTrack.OFFICER
                        || existing.careerOrigin != com.dwurdy.straja.domain.model.CareerTrack.MILITARY
                        || existing.employmentMode != com.dwurdy.straja.domain.model.EmploymentMode.FULL_TIME
                        || !"hq".equals(existing.homeStationId)
                        || existing.membershipStatus != com.dwurdy.straja.domain.model.PersonnelStatus.AUTHORIZED_ACTIVE);
        var record = v2PersonnelService.ensureCommissioner(subjectUuid);
        if (!record.hasAppointment(com.dwurdy.straja.domain.model.AppointmentType.COMMISSIONER, now)) {
            v2PersonnelService.appointInternal(actor.uuid().toString(), subjectUuid,
                    com.dwurdy.straja.domain.model.AppointmentType.COMMISSIONER, "hq", "", null);
        }
        int revoked = 0;
        for (var other : v2PersonnelService.all()) {
            if (other == null || subjectUuid.equals(other.playerUuid)) continue;
            for (var appt : other.appointments) {
                if (appt != null && appt.type == com.dwurdy.straja.domain.model.AppointmentType.COMMISSIONER
                        && appt.activeAt(now)) {
                    v2PersonnelService.revokeAppointmentInternal(actor.uuid().toString(),
                            other.playerUuid, appt.appointmentId);
                    revoked++;
                }
            }
        }
        audit.record(AuditActions.PERSONNEL_AUTHORIZE, actor.name(), actor.uuid().toString(),
                players.displayName(subjectUuid), subjectUuid, AuditResults.SUCCESS,
                "appointment=COMMISSIONER");
        actor.tell(Tr.t("Commissioner appointed: %s%s The mandate is saved in the personnel registry; no "
                + "restart needed.%s",
                players.displayName(subjectUuid),
                (revoked > 0 ? Tr.t(", %s earlier mandate(s) revoked.", revoked) : "."),
                (reshaped ? Tr.t(" The personnel record was aligned with the commissioner rank.") : "")));
    }

    /** Accepts a player name/uuid (online or virtual) or a bare UUID. */
    private String resolveSubjectUuid(String arg) {
        if (arg == null || arg.isBlank()) return null;
        PlayerGateway target = players.findPlayer(arg.trim());
        if (target != null) return target.uuid().toString();
        try {
            return java.util.UUID.fromString(arg.trim()).toString();
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String commissionerLabel(SetupChecklist.Probes probes,
                                            com.dwurdy.straja.domain.model.PersonnelRecord appointed) {
        if (appointed != null && appointed.playerUuid != null && !appointed.playerUuid.isBlank()) {
            return Tr.t("appointed · %s", appointed.playerUuid.substring(0, 8));
        }
        var policies = probes.policies();
        if (policies == null) return "";
        return policies.commissionerUuid != null && !policies.commissionerUuid.isBlank()
                ? "config uuid " + policies.commissionerUuid
                : "config " + String.valueOf(policies.commissionerName);
    }

    private static String check(boolean done) {
        return done ? "✓" : "✗";
    }

    /** One-shot: stamps every administrative location at the player's position. */
    public void setupLocationsHere(PlayerGateway player) {
        setupLocationsAt(player, player.dimension(), player.x(), player.y(), player.z());
    }

    /** Same batch write as {@link #setupLocationsHere}, at an explicit position (admin tools). */
    public void setupLocationsAt(PlayerGateway player, String dimension, double x, double y, double z) {
        if (!players.isCommissioner(player)) {
            player.refuse("straja.duty.locations_commissioner", "straja.remedy.ask_commissioner");
            return;
        }
        SetupData setup = ctx.setup().read();
        for (String key : SetupData.LOCATION_KEYS) {
            var location = new SetupData.Location();
            location.dimension = dimension;
            location.x = Math.floor(x);
            location.y = Math.floor(y);
            location.z = Math.floor(z);
            setup.locations.put(key, location);
        }
        ctx.setup().write(setup);
        player.tell(Tr.t("All %s admin locations were saved here. Move them one by one with /straja "
                + "set-location <name>.", SetupData.LOCATION_KEYS.length));
    }

    /** The height closest to {@code y} where a player can stand, so a route on a hill stays reachable. */
    private double groundNear(String dimension, double x, double y, double z) {
        int bx = (int) x, bz = (int) z;
        for (int i = 0; i <= 48; i++) {
            int feet = (int) y + (i % 2 == 0 ? -i / 2 : (i + 1) / 2);
            var below = ctx.world().blockAt(dimension, bx, feet - 1, bz);
            var at = ctx.world().blockAt(dimension, bx, feet, bz);
            var above = ctx.world().blockAt(dimension, bx, feet + 1, bz);
            if (below != null && at != null && above != null
                    && below.solid() && at.traversable() && above.traversable()) return feet;
        }
        return y;
    }

    /**
     * One-shot: lays the configured patrol route as a ring around the player
     * and seeds a default mission time for each leg. Works for any number of
     * checkpoint slots; re-running re-centers the ring.
     */
    public void setupPatrol(PlayerGateway player) {
        if (!players.isCommissioner(player)) {
            player.refuse("straja.duty.checkpoints_commissioner", "straja.remedy.ask_commissioner");
            return;
        }
        SetupData setup = ctx.setup().read();
        int n = setup.checkpoints.size();
        if (n == 0) {
            player.refuse("straja.duty.no_checkpoint_slots", "straja.remedy.ask_commissioner");
            return;
        }
        int radius = 8;
        double baseX = Math.floor(player.x());
        double baseY = Math.floor(player.y());
        double baseZ = Math.floor(player.z());
        for (int i = 0; i < n; i++) {
            var point = setup.checkpoints.get(i);
            double angle = 2 * Math.PI * i / n;
            point.dimension = player.dimension();
            point.x = baseX + Math.round(radius * Math.cos(angle));
            point.z = baseZ + Math.round(radius * Math.sin(angle));
            point.y = groundNear(point.dimension, point.x, baseY, point.z);
            setup.missionMinutes.putIfAbsent(point.id, defaultMissionMinutes());
        }
        ctx.setup().write(setup);
        player.tell(Tr.t("A circular route with a %s-block radius was created around you (%s checkpoints). "
                + "Move them with /straja set-checkpoint <id>.", radius, n));
    }

    private int defaultMissionMinutes() {
        return Math.min(ctx.policies().missionMaxMinutes, Math.max(30, ctx.policies().missionMinMinutes));
    }

    // ------------------------------------------------------------ status / rules / inbox

    @Override
    public void showStatus(PlayerGateway player) {
        GuardState state = players.state(player);
        player.tell(Tr.t("%s, %s. Wages to collect: %s coins. Service points: %s. Requisition points: %s.", players.isCommissioner(player) ? ctx.policies().commissionerTitle
                        : ctx.policies().rankName(state.rank), dutyLabel(state),
                state.unpaidSalary, state.serviceBlocks, state.requisitionPoints));
        if (state.nativeFaction != null && !state.nativeFaction.isBlank()) {
            player.tell(Tr.t("Native faction: %s%s", state.nativeFaction,
                    (state.duty ? Tr.t(", during a shift you are a Guard of the Castle.") : ".")));
        }
        if (state.specializations != null && !state.specializations.isEmpty()) {
            player.tell(Tr.t("Functions: %s.", String.join(", ", state.specializations)));
        }
        if (state.resignationPending) {
            player.tell(Tr.t("Resignation pending. You can sign it in %s.",
                    prettyTime(state.resignationDeadlineAt)));
        }
        if (state.resigned) {
            player.tell(Tr.t("Resignation signed. You can return %s. Rank on return: Lieutenant at most.", prettyTime(state.rejoinAvailableAt)));
            return;
        }
        if (state.duty) {
            if (state.patrolIndex < state.route.size()) {
                String place = checkpointPlace(state.route.get(state.patrolIndex));
                if ("ACTIVE".equals(state.patrolState)) {
                    player.tell(Tr.t("Go to %s.", place));
                } else if ("WAITING".equals(state.patrolState)) {
                    player.tell(Tr.t("Next checkpoint: %s, opens in %s.", place,
                            prettyTime(state.waitingUntil)));
                }
            }
        }
    }

    private static String dutyLabel(GuardState state) {
        if (!state.duty) return Tr.t("off duty");
        return switch (state.mode == null ? "" : state.mode) {
            case "NORMAL" -> Tr.t("on patrol");
            case "FREE" -> Tr.t("on a free shift");
            case "WORK" -> Tr.t("on a work shift");
            case "SPECIAL" -> Tr.t("on special duty");
            default -> Tr.t("on duty");
        };
    }

    @Override
    public void showRules(PlayerGateway player) {
        GuardState state = players.state(player);
        String title = players.isCommissioner(player) ? ctx.policies().commissionerTitle : ctx.policies().rankName(state.rank);
        player.tell(Tr.t("Ranks: %s; trades: %s; you are %s.", ctx.policies().rankNames.entrySet().stream()
                .sorted(java.util.Map.Entry.comparingByKey())
                .map(java.util.Map.Entry::getValue)
                .collect(java.util.stream.Collectors.joining(" → ")), ctx.policies().tradeRankNames.entrySet().stream()
                .sorted(java.util.Map.Entry.comparingByKey())
                .map(java.util.Map.Entry::getValue)
                .collect(java.util.stream.Collectors.joining(" → ")), title));
        player.tell(Tr.t("Sign up at Reception: as a soldier (a 6-question exam at the Instructor, at least 5 "
                + "correct) or in the trades (you file a job request, the Commissioner approves it)."));
        player.tell(Tr.t("Promotion is a petition filed at the Secretary with a written reason; the "
                + "Commissioner reads it and approves or rejects it."));
        player.tell(Tr.t("Officers (Lieutenant, Captain, Colonel) are full-time and share the same rights: "
                + "missions, documents, complaints, rewards. The Commissioner appoints and approves "
                + "requests."));
        player.tell(DutyEngine.freeBeat(ctx.policies())
                ? Tr.t("Patrol: %s attendance beats; the shift stays open while you are on duty; attendance "
                        + "pays the base rate, responses pay %s×.",
                        ctx.setup().read().checkpoints.size(), ctx.policies().dutyResponseMultiplier)
                : Tr.t("Patrol: %s checkpoints; %s minutes between points; a shift lasts at most %s real "
                        + "minutes.", ctx.setup().read().checkpoints.size(),
                        ctx.policies().checkpointUnlockMinutes, ctx.policies().patrolMaxMinutes));
        player.tell(Tr.t("Salary: hourly pay, building up continuously. Coins: 1 / 64 / 4096 / 262144 Bronze."));
        player.tell(Tr.t("Your rank equipment is yours for good; a promotion brings a new kit + a bonus of "
                + "%sh of salary. Reserves come from the Armorer for requisition points.",
                ctx.policies().promotionBonusHours));
        player.tell(Tr.t("Special Duty pauses the checkpoints for a while and needs authorization. Reports go "
                + "to the Commissioner."));
        player.tell(Tr.t("You sign a resignation with the Commissioner. You can return after the cooldown, as "
                + "Lieutenant at most."));
        var training = pendingModules(state);
        player.tell(!training.isEmpty()
                ? Tr.t("Training available: %s modules. Talk to the Instructor for the next question.", training.size())
                : Tr.t("You finished the training available for your rank."));
    }

    public void addInbox(String type, String sender, String text) {
        var messages = ctx.inbox().read();
        InboxMessage message = new InboxMessage();
        message.type = type;
        message.sender = sender;
        message.text = text;
        message.at = now();
        messages.add(message);
        ctx.inbox().write(messages);
    }

    public void report(PlayerGateway player, String text) {
        if (text == null || text.isBlank()) {
            player.refuse("straja.duty.report_blank", "straja.remedy.fix_retry");
            return;
        }
        addInbox("REPORT", player.name(), text.trim());
        player.tell(Tr.t("The report was sent to the Commissioner."));
    }

    public void message(PlayerGateway player, String text) {
        if (text == null || text.isBlank()) {
            player.refuse("straja.inbox.message_empty", "straja.remedy.fix_retry");
            return;
        }
        addInbox("MESSAGE", player.name(), text.trim());
        player.tell(Tr.t("The message was sent to the Commissioner."));
    }

    public void request(PlayerGateway player, String text) {
        if (text == null || text.isBlank()) {
            player.refuse("straja.inbox.request_empty", "straja.remedy.fix_retry");
            return;
        }
        addInbox("REQUEST", player.name(), text.trim());
        player.tell(Tr.t("The request was sent to the Commissioner."));
    }

    /**
     * Announced absence ("Dacă urmează să lipsiți, anunțați Comandamentul"):
     * the member files a notice covering the weekly activity minimum for
     * the declared window. Audited — the Comandament reads the ledger.
     */
    public void declareAbsence(PlayerGateway player, int days, String reason) {
        if (v2PersonnelService == null) {
            player.refuse("straja.duty.no_v2", "straja.remedy.ask_commissioner");
            return;
        }
        if (days <= 0 || days > ctx.policies().absenceMaxNoticeDays) {
            player.refuse("straja.absence.days_invalid", "straja.remedy.fix_retry",
                    ctx.policies().absenceMaxNoticeDays);
            return;
        }
        try {
            long until = now() + days * 86_400_000L;
            var record = v2PersonnelService.declareAbsence(player.uuid().toString(), until, reason);
            audit.record(AuditActions.PERSONNEL_ABSENCE, player.name(), player.uuid().toString(),
                    player.name(), player.uuid().toString(), AuditResults.SUCCESS,
                    "until=" + until + (reason == null || reason.isBlank() ? "" : " reason=" + reason));
            player.tell(Tr.t("Absence recorded for %s days%s Command was notified.", days,
                    (record.absenceReason.isBlank() ? "." : Tr.t(", reason: %s", record.absenceReason))));
        } catch (IllegalStateException | IllegalArgumentException e) {
            player.refuse("straja.absence.not_member", "straja.remedy.reception");
        }
    }

    // ------------------------------------------------------------ activity tracking

    /** Anti-AFK: called once per server tick for each online player. */
    @Override
    public DutyEngine.TickResult tickPlayerDuty(PlayerGateway player) {
        GuardState state = players.state(player);
        if (!state.duty) return new DutyEngine.TickResult(List.of());
        long current = now();
        // Free-duty ranks are trusted: salary accrues without the movement gate.
        var activity = "FREE".equals(state.mode)
                ? new ActivityResult(current, false, false, false)
                : prepareSalaryActivity(player, state, current);
        var result = DutyEngine.tickDuty(state, current, salaryFor(player, state),
                ctx.setup().read().missionMinutes, ctx.policies(), activity.accrualNow);
        if (!state.duty) {
            restoreDutyFaction(player, state);
        }
        if (activity.pausing) {
            state.salaryActivityPaused = true;
            player.tell(Tr.t("Your salary stopped building up: no movement for %ss. Move to resume.", ctx.policies().salaryActivityGraceSeconds));
        }
        players.save(player.uuid(), state);
        notifyEvents(player, result.events());
        // On-duty presence is activity too — the weekly minimum counts it.
        if (v2PersonnelService != null) {
            v2PersonnelService.noteActivity(player.uuid().toString(), current);
        }
        return result;
    }

    /** Movement-based salary activity gate; returns the accrual timestamp. */
    public ActivityResult prepareSalaryActivity(PlayerGateway player, GuardState state, long current) {
        var p = ctx.policies();
        long graceMs = Math.max(0, p.salaryActivityGraceSeconds) * 1000L;
        double threshold = Math.max(0, p.salaryActivityMoveThreshold);
        if (!state.duty) return new ActivityResult(current, false, false, false);

        Long lastAt = state.lastDutyActivityAt;
        boolean missingMarker = lastAt == null || state.lastDutyActivityX == null
                || state.lastDutyActivityY == null || state.lastDutyActivityZ == null;
        if (missingMarker) {
            state.lastAccrualAt = current;
            state.dutyRemainderMs = 0;
            state.lastDutyActivityAt = current;
            state.lastDutyActivityX = player.x();
            state.lastDutyActivityY = player.y();
            state.lastDutyActivityZ = player.z();
            state.salaryActivityPaused = false;
            return new ActivityResult(current, false, false, false);
        }

        double dx = player.x() - state.lastDutyActivityX;
        double dy = player.y() - state.lastDutyActivityY;
        double dz = player.z() - state.lastDutyActivityZ;
        boolean moved = Math.sqrt(dx * dx + dy * dy + dz * dz) >= threshold;

        if (moved) {
            boolean wasPaused = state.salaryActivityPaused;
            boolean crossedGrace = !wasPaused && current - lastAt >= graceMs;
            state.lastDutyActivityAt = current;
            state.lastDutyActivityX = player.x();
            state.lastDutyActivityY = player.y();
            state.lastDutyActivityZ = player.z();
            state.salaryActivityPaused = false;
            if (wasPaused || crossedGrace) {
                state.lastAccrualAt = current;
                state.dutyRemainderMs = 0;
            }
            return new ActivityResult(current, true, false, wasPaused);
        }

        if (state.salaryActivityPaused) {
            state.lastAccrualAt = current;
            return new ActivityResult(current, false, false, false);
        }
        if (current - lastAt >= graceMs) {
            return new ActivityResult(lastAt + graceMs, false, true, false);
        }
        return new ActivityResult(current, false, false, false);
    }

    /** Marks an authorized command as real activity (closes the AFK gap). */
    public void markDutyActivity(PlayerGateway player, GuardState state, long current) {
        if (!state.duty) return;
        boolean wasPaused = state.salaryActivityPaused;
        Long lastAt = state.lastDutyActivityAt;
        long graceMs = Math.max(0, ctx.policies().salaryActivityGraceSeconds) * 1000L;
        boolean crossedGrace = !wasPaused && lastAt != null && current - lastAt >= graceMs;
        state.lastDutyActivityAt = current;
        state.lastDutyActivityX = player.x();
        state.lastDutyActivityY = player.y();
        state.lastDutyActivityZ = player.z();
        state.salaryActivityPaused = false;
        if (wasPaused || crossedGrace) {
            state.lastAccrualAt = current;
            state.dutyRemainderMs = 0;
        }
    }

    public record ActivityResult(long accrualNow, boolean moved, boolean pausing, boolean resumed) {}
}
