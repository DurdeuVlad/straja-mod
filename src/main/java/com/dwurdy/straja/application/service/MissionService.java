package com.dwurdy.straja.application.service;

import com.dwurdy.straja.application.StrajaContext;
import com.dwurdy.straja.application.port.in.MissionRoleplayUseCase;
import com.dwurdy.straja.application.port.out.DeliveryProvider;
import com.dwurdy.straja.application.port.out.PlayerGateway;
import com.dwurdy.straja.domain.model.Capability;
import com.dwurdy.straja.domain.model.GuardState;
import com.dwurdy.straja.domain.model.ItemSpec;
import com.dwurdy.straja.domain.model.Mission;
import com.dwurdy.straja.domain.model.MissionBudget;
import com.dwurdy.straja.domain.model.MissionDraft;
import com.dwurdy.straja.domain.model.MissionObjective;
import com.dwurdy.straja.domain.model.MissionPosting;
import com.dwurdy.straja.domain.model.MissionStore;
import com.dwurdy.straja.domain.model.MissionTemplate;
import com.dwurdy.straja.domain.model.MissionTemplateStore;
import com.dwurdy.straja.domain.model.PermissionLevel;
import com.dwurdy.straja.domain.model.Rank;
import com.dwurdy.straja.domain.model.SetupData;
import com.dwurdy.straja.domain.model.StoragePoint;
import com.dwurdy.straja.domain.model.Tr;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import com.dwurdy.straja.domain.model.Text;
import com.dwurdy.straja.domain.model.AuditActions;
import com.dwurdy.straja.domain.model.AuditResults;

/**
 * Mission lifecycle — a structural port of the reference mission subsystem:
 * draft → sign → package (Envelope sealed package) → issue to a subordinate →
 * invite/join → accept → report → complete → per-participant reward claims.
 * Every external effect is persisted before it runs so a crash or a failed
 * Envelope delivery never loses the mission or pays twice.
 */
public class MissionService implements MissionRoleplayUseCase {
    public static final String ORDER_BOOK = "straja:order_book";
    public static final String MISSION_CARNET = "straja:mission_carnet";
    private static final long MINUTE_MS = 60_000L;
    private static final long DAY_MS = 24 * 60 * MINUTE_MS;
    private static final int POSTING_DAYS = 7;
    /** Missions taken from a board close by themselves once their goal is met. */
    private static final String BOARD_ORIGIN = "BOARD";

    private final StrajaContext ctx;
    private final PlayerService players;
    private final AuditService audit;
    /** Receives the item id and count of goods handed in for missions. */
    private java.util.function.BiConsumer<String, Integer> supply = (item, count) -> {};

    public MissionService(StrajaContext ctx, PlayerService players, AuditService audit) {
        this.ctx = ctx;
        this.players = players;
        this.audit = audit;
    }

    public void useSupply(java.util.function.BiConsumer<String, Integer> receiver) {
        this.supply = receiver;
    }

    private long now() {
        return ctx.clock().nowMillis();
    }

    private MissionStore store() {
        return ctx.missions().read();
    }

    private static String playerKey(PlayerGateway player) {
        String uuid = player.uuid() == null ? "" : player.uuid().toString();
        return !uuid.isEmpty() ? uuid : PlayerService.canon(player.name());
    }

    private static boolean identityMatches(PlayerGateway player, Mission.Identity id) {
        return id != null && PlayerService.identityMatches(player, id.uuid, id.name);
    }

    private boolean missionAuthority(PlayerGateway player) {
        return players.isCommissioner(player)
                || players.hasCapability(player, Capability.CREATE_MISSIONS);
    }

    private boolean targetMatches(PlayerGateway player, Mission mission) {
        for (var entry : mission.assignees) {
            if (identityMatches(player, entry)) return true;
        }
        return false;
    }

    private boolean issuerMatches(PlayerGateway player, Mission mission) {
        return PlayerService.identityMatches(player, mission.issuerUuid, mission.issuer);
    }

    /** Non-refusing eligibility mirror of join()'s member-state gates. */
    private boolean memberJoinable(PlayerGateway player, Mission mission) {
        var state = players.state(player.uuid());
        return players.permissionLevel(player, state).atLeast(
                        com.dwurdy.straja.domain.model.PermissionLevel.GUARD)
                && state.rank >= mission.minimumRank
                && !state.resigned && !state.fired && !state.suspended
                && !state.resignationPending;
    }

    private boolean invitedMatches(PlayerGateway player, Mission mission) {
        for (var entry : mission.invited) {
            if (identityMatches(player, entry)) return true;
        }
        return false;
    }

    private boolean declinedMatches(PlayerGateway player, Mission mission) {
        for (var entry : mission.declined) {
            if (identityMatches(player, entry)) return true;
        }
        return false;
    }

    private boolean hasCarnet(PlayerGateway player) {
        var hand = player.mainHand();
        return hand != null && (ORDER_BOOK.equals(hand.id()) || MISSION_CARNET.equals(hand.id()));
    }

    private boolean atSecretary(PlayerGateway player) {
        SetupData.Location location = ctx.setup().read().location("secretary");
        if (location == null) return true; // unconfigured: local tests stay usable
        if (location.dimension != null && !location.dimension.equals(player.dimension())) return false;
        double dx = player.x() - location.x, dy = player.y() - location.y, dz = player.z() - location.z;
        return dx * dx + dy * dy + dz * dz <= 36;
    }

    private boolean timeValid(int minutes) {
        return minutes >= ctx.policies().missionMinMinutes && minutes <= ctx.policies().missionMaxMinutes;
    }

    private boolean rewardValid(int reward) {
        return reward >= 0 && reward <= ctx.policies().missionMaxReward;
    }

    /** Target must be an online active subordinate with a lower rank. */
    private String targetEligibility(PlayerGateway issuer, PlayerGateway target) {
        if (target == null || PlayerService.canon(target.name()).equals(PlayerService.canon(issuer.name()))) {
            return "self_or_offline";
        }
        GuardState targetState = players.state(target.uuid());
        if (targetState.rank < Rank.STAGIAR.level() || targetState.resigned || targetState.fired
                || targetState.suspended || targetState.resignationPending) return "inactive_target";
        if (!players.isCommissioner(issuer)) {
            GuardState issuerState = players.state(issuer.uuid());
            if (targetState.rank >= issuerState.rank) return "peer_or_superior";
        }
        return "ok";
    }

    private boolean targetAllowed(PlayerGateway issuer, PlayerGateway target) {
        String eligibility = targetEligibility(issuer, target);
        if ("ok".equals(eligibility)) return true;
        switch (eligibility) {
            case "self_or_offline" ->
                    issuer.refuse("straja.mission.self_handoff", "straja.remedy.fix_retry");
            case "inactive_target" ->
                    issuer.refuse("straja.mission.recipient_inactive", "straja.remedy.fix_retry");
            default ->
                    issuer.refuse("straja.mission.recipient_rank", "straja.remedy.fix_retry");
        }
        return false;
    }

    private boolean scopeValid(PlayerGateway issuer, int minimumRank, int maxAssignees) {
        if (minimumRank < Rank.STAGIAR.level() || minimumRank > Rank.COLONEL.level()) {
            issuer.refuse("straja.mission.min_rank_invalid", "straja.remedy.fix_retry");
            return false;
        }
        int configuredMax = Math.max(1, ctx.policies().missionMaxAssignees);
        if (maxAssignees < 1 || maxAssignees > configuredMax) {
            issuer.refuse("straja.mission.slots_invalid", "straja.remedy.fix_retry", configuredMax);
            return false;
        }
        if (!players.isCommissioner(issuer)
                && minimumRank >= players.state(issuer.uuid()).rank) {
            issuer.refuse("straja.mission.min_rank_too_high", "straja.remedy.fix_retry");
            return false;
        }
        return true;
    }

    private int openCountFor(PlayerGateway target, MissionStore store) {
        int count = 0;
        for (Mission m : store.missions) {
            if (m.isOpen() && targetMatches(target, m)) count++;
        }
        return count;
    }

    // ------------------------------------------------------------ issuer budget

    private long budgetWindow(long timestamp) {
        return timestamp / DAY_MS;
    }

    private int issuerRewardLimit() {
        return Math.max(0, ctx.policies().missionMaxRewardPerIssuerPerDay);
    }

    private record Budget(boolean ok, String key, int used, int limit) {}

    private Budget reserveIssuerBudget(MissionStore store, PlayerGateway issuer, int reward) {
        int limit = issuerRewardLimit();
        if (reward <= 0) return new Budget(true, "", 0, limit);
        String key = budgetWindow(now()) + ":" + playerKey(issuer);
        Integer raw = store.rewardBudgets.get(key);
        int used = raw == null ? 0 : Math.max(0, raw); // negative/corrupt counters fail closed
        if (reward > limit || used + reward > limit) {
            return new Budget(false, key, used, limit);
        }
        store.rewardBudgets.put(key, used + reward);
        long currentWindow = budgetWindow(now());
        store.rewardBudgets.keySet().removeIf(k -> {
            try {
                return Long.parseLong(k.split(":", 2)[0]) < currentWindow - 7;
            } catch (NumberFormatException e) {
                return false;
            }
        });
        return new Budget(true, key, used + reward, limit);
    }

    private void releaseIssuerBudget(MissionStore store, Mission mission) {
        if (mission == null || !"RESERVED".equals(mission.issuerBudgetStatus)
                || mission.issuerBudgetAmount <= 0) return;
        Integer used = store.rewardBudgets.get(mission.issuerBudgetKey);
        if (used != null) {
            store.rewardBudgets.put(mission.issuerBudgetKey, Math.max(0, used - mission.issuerBudgetAmount));
        }
        mission.issuerBudgetStatus = "RELEASED";
        mission.issuerBudgetReleasedAt = now();
    }

    // ------------------------------------------------------------ draft (carnet)

    public void giveCarnet(PlayerGateway player) {
        if (!missionAuthority(player)) {
            player.refuse("straja.mission.book_rank", "straja.remedy.ask_comisar");
            return;
        }
        player.give(ItemSpec.of(ORDER_BOOK, 1).named(Tr.t("Carnetul de Ordine")));
        player.tell(Tr.t("Ai primit Carnetul de Ordine. Itemul este reutilizabil și nu se consumă."));
    }

    private MissionDraft draft(PlayerGateway player, MissionStore store) {
        return store.drafts.get(playerKey(player));
    }

    public void draftStatus(PlayerGateway player) {
        var draft = draft(player, store());
        if (draft == null) {
            player.refuse("straja.mission.no_order", "straja.remedy.retry");
            return;
        }
        player.tell(Tr.t("Ordin: %s min, reward %s monede, începe %s — %s | rang minim: %s | max "
                + "participanți: %s | semnat: %s | împachetat: %s | copii: %s/%s | fond rămas: %s monede.",
                draft.minutes, draft.reward, Tr.t(draft.startLabel), draft.objective,
                ctx.policies().rankName(draft.minimumRank), draft.maxAssignees,
                (draft.signedBy.isEmpty() ? Tr.t("nu") : draft.signedBy), (draft.packagedAt != null ? Tr.t("da") : Tr.t("nu")),
                draft.issuedCount, draft.maxCopies, draft.remainingRewardPool));
    }

    /** Parses "acum" or YYYY-MM-DDTHH:MM against the schedule window. */
    public record StartParse(boolean ok, long at, String label, String errorKey, Object[] errorArgs) {}

    public StartParse parseStart(String raw) {
        String value = raw == null ? "" : raw.trim();
        long referenceNow = now();
        if ("acum".equalsIgnoreCase(value) || "now".equalsIgnoreCase(value)) return new StartParse(true, referenceNow, "acum", null, new Object[0]);
        var match = java.util.regex.Pattern.compile("^(\\d{4})-(\\d{2})-(\\d{2})T(\\d{2}):(\\d{2})$").matcher(value);
        if (!match.matches()) {
            return new StartParse(false, 0, "", "straja.mission.start_format", new Object[0]);
        }
        java.time.LocalDateTime date;
        try {
            date = java.time.LocalDateTime.of(
                    Integer.parseInt(match.group(1)), Integer.parseInt(match.group(2)),
                    Integer.parseInt(match.group(3)), Integer.parseInt(match.group(4)),
                    Integer.parseInt(match.group(5)));
        } catch (java.time.DateTimeException e) {
            return new StartParse(false, 0, "", "straja.mission.start_invalid", new Object[0]);
        }
        long at = date.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        if (at < referenceNow - MINUTE_MS) {
            return new StartParse(false, 0, "", "straja.mission.start_past", new Object[0]);
        }
        long maxDays = Math.max(1, ctx.policies().missionMaxScheduleDays);
        if (at > referenceNow + maxDays * DAY_MS) {
            return new StartParse(false, 0, "", "straja.mission.start_horizon", new Object[]{maxDays});
        }
        return new StartParse(true, at, value, null, new Object[0]);
    }

    public void draftWrite(PlayerGateway player, int minutes, String startRaw, int reward,
                           int xpReward, String objective) {
        if (!draftGate(player)) return;
        if (!timeValid(minutes)) {
            player.refuse("straja.mission.eta_invalid", "straja.remedy.fix_retry", ctx.policies().missionMinMinutes, ctx.policies().missionMaxMinutes);
            return;
        }
        var start = parseStart(startRaw);
        if (!start.ok()) {
            player.refuse(start.errorKey(), "straja.remedy.fix_retry", start.errorArgs());
            return;
        }
        if (!rewardValid(reward)) {
            player.refuse("straja.mission.reward_invalid", "straja.remedy.fix_retry", ctx.policies().missionMaxReward);
            return;
        }
        int xp = xpReward < 0 ? derivedXp(minutes) : xpReward;
        if (xp > ctx.policies().missionMaxXpReward) {
            player.refuse("straja.mission.xp_invalid", "straja.remedy.fix_retry", ctx.policies().missionMaxXpReward);
            return;
        }
        if (objective == null || objective.isBlank()) {
            player.refuse("straja.mission.objective_after_start", "straja.remedy.fix_retry");
            return;
        }
        if (!goalValid(player, objective)) return;
        var store = store();
        var draft = new MissionDraft();
        draft.issuer = player.name();
        draft.issuerUuid = player.uuid() == null ? "" : player.uuid().toString();
        draft.objective = objective.substring(0, Math.min(objective.length(), ctx.policies().envelopeMaxBodyLength));
        draft.minutes = minutes;
        draft.reward = reward;
        draft.xpReward = xp;
        draft.maxCopies = Math.max(1, ctx.policies().missionMaxCopiesPerDraft);
        draft.rewardPool = Math.min(ctx.policies().missionMaxRewardPool, reward * draft.maxCopies);
        draft.minimumRank = ctx.policies().missionDefaultMinimumRank;
        draft.maxAssignees = 1;
        draft.rewardCommitted = 0;
        draft.remainingRewardPool = draft.rewardPool;
        draft.startAt = start.at();
        draft.startLabel = start.label();
        draft.issuedCount = 0;
        store.drafts.put(playerKey(player), draft);
        ctx.missions().write(store);
        player.tell(Tr.t("Ordin scris: %s B și %s puncte de serviciu per participant. Verifică detaliile "
                + "la secretară, apoi semnează și sigilează-l în Carnetul de Ordine.", reward, xp));
    }

    /**
     * XP follows duty-time pacing: one service block per serviceBlockMinutes of
     * work, capped by missionMaxXpReward. Officers may set it explicitly on the
     * order form; an unset field derives the default.
     */
    private int derivedXp(int minutes) {
        int unit = Math.max(1, ctx.policies().serviceBlockMinutes);
        return Math.min(ctx.policies().missionMaxXpReward,
                (int) Math.ceil((double) Math.max(0, minutes) / unit));
    }

    public void draftScope(PlayerGateway player, String rankName, int maxAssignees,
                           Boolean openRecruitment) {
        if (!draftGate(player)) return;
        var store = store();
        var draft = draft(player, store);
        if (draft == null) {
            player.refuse("straja.mission.write_order_first", "straja.remedy.fix_retry");
            return;
        }
        int minimumRank = rankValue(rankName);
        if (!scopeValid(player, minimumRank, maxAssignees)) return;
        draft.minimumRank = minimumRank;
        draft.maxAssignees = maxAssignees;
        draft.openRecruitment = openRecruitment == null ? draft.openRecruitment : openRecruitment;
        // Scope changes invalidate the signature and seal.
        draft.signedBy = "";
        draft.signedAt = null;
        draft.packagedAt = null;
        ctx.missions().write(store);
        player.tell(Tr.t("Sfera ordinului: minim %s, maximum %s participanți%s. Semnează și sigilează din "
                + "nou.", ctx.policies().rankName(minimumRank), maxAssignees,
                (draft.openRecruitment ? Tr.t(", deschis tuturor celor eligibili") : Tr.t(", pe invitație"))));
    }

    private int rankValue(String name) {
        if (name == null) return -1;
        return switch (PlayerService.canon(name)) {
            case "junior", "trainee", "stagiar", "civil" -> Rank.STAGIAR.level();
            case "guard", "strajer", "străjer" -> Rank.GUARD.level();
            case "senior", "sergent" -> Rank.LOCOTENENT.level();
            case "lieutenant", "locotenent" -> Rank.LOCOTENENT.level();
            case "captain", "capitan", "căpitan" -> Rank.CAPITAN.level();
            case "colonel" -> Rank.COLONEL.level();
            default -> {
                try {
                    yield Integer.parseInt(name.trim());
                } catch (NumberFormatException e) {
                    yield -1;
                }
            }
        };
    }

    public void draftSign(PlayerGateway player) {
        if (!draftGate(player)) return;
        var store = store();
        var draft = draft(player, store);
        if (draft == null) {
            player.refuse("straja.mission.no_draft", "straja.remedy.retry");
            return;
        }
        draft.signedBy = player.name();
        draft.signedAt = now();
        draft.packagedAt = null;
        ctx.missions().write(store);
        player.tell(Tr.t("Ordin semnat de %s. Sigilează-l în Carnetul de Ordine.", player.name()));
    }

    public void draftPackage(PlayerGateway player) {
        if (!draftGate(player)) return;
        var store = store();
        var draft = draft(player, store);
        if (draft == null || draft.signedBy.isEmpty()) {
            player.refuse("straja.mission.sign_first", "straja.remedy.fix_retry");
            return;
        }
        draft.packagedAt = now();
        ctx.missions().write(store);
        player.tell(Tr.t("Ordin împachetat și gata de predare. Dă click dreapta pe subordonat cu carnetul "
                + "de ordine."));
    }

    private boolean draftGate(PlayerGateway player) {
        if (!missionAuthority(player)) {
            player.refuse("straja.mission.book_use_rank", "straja.remedy.ask_comisar");
            return false;
        }
        if (!hasCarnet(player)) {
            player.refuse("straja.mission.hold_ledger", "straja.remedy.fix_retry");
            return false;
        }
        return true;
    }

    // ------------------------------------------------------------ §13 templates + calculated budgets

    private MissionTemplateStore templateStore() {
        var store = ctx.missionTemplates().read();
        if (!store.seeded) {
            store.seeded = true;
            seed(store, Tr.t("Patrulare suplimentară"), 2, 2.0, 1.0, 2, 120,
                    Tr.t("Parcurge ruta de patrulare alocată și raportează incidențele."), true);
            seed(store, Tr.t("Escortă oficială"), 2, 1.5, 1.5, 2, 90,
                    Tr.t("Însoțește oficialul sau încărcătura pe traseul indicat până la destinație."), false);
            seed(store, Tr.t("Pază de cartier"), 1, 2.0, 1.0, 1, 120,
                    Tr.t("Menține prezența la punctul indicat și notează mișcările suspecte."), true);
            ctx.missionTemplates().write(store);
        }
        return store;
    }

    private void seed(MissionTemplateStore store, String name, int minRank, double hours,
                      double risk, int maxPaid, int deadlineMinutes, String objective,
                      boolean supersedesPatrol) {
        var t = new MissionTemplate();
        t.id = "T" + store.nextId++;
        t.name = name;
        t.minRank = minRank;
        t.estimatedHours = hours;
        t.risk = risk;
        t.maxPaidParticipants = maxPaid;
        t.deadlineMinutes = deadlineMinutes;
        t.objective = objective;
        t.supersedesPatrol = supersedesPatrol;
        t.createdAt = t.updatedAt = now();
        store.templates.put(t.id, t);
    }

    /** Per-participant reward in Bronze, re-derived from the current wage table. */
    private int calculatedReward(MissionTemplate t) {
        return MissionBudget.perParticipant(
                ctx.policies().salaryPerHour(t.minRank), t.estimatedHours, t.risk);
    }

    private static String num(double v) {
        return v == Math.floor(v) && !Double.isInfinite(v)
                ? String.valueOf((long) v) : String.format(java.util.Locale.ROOT, "%.2f", v);
    }

    /** Issuer preview: enabled templates with live-calculated budgets. */
    public void templateList(PlayerGateway player) {
        if (!missionAuthority(player)) {
            player.refuse("straja.mission.templates_rank", "straja.remedy.ask_comisar");
            return;
        }
        var templates = templateStore().enabled();
        if (templates.isEmpty()) {
            player.refuse("straja.mission.no_templates", "straja.remedy.ask_comisar");
            return;
        }
        player.tell(Tr.t("Șabloane de misiune (recompense derivate din salariul orar curent):"));
        for (var t : templates) {
            int per = calculatedReward(t);
            player.tell(Tr.t("%s „%s” — %s %s B/h × %s h × risc %s = %s B/participant | max %s plătiți | "
                    + "buget %s B | termen %s min%s", t.id, t.name, ctx.policies().rankName(t.minRank),
                    ctx.policies().salaryPerHour(t.minRank), num(t.estimatedHours), num(t.risk), per,
                    t.maxPaidParticipants, MissionBudget.teamBudget(per, t.maxPaidParticipants),
                    t.deadlineMinutes, (t.supersedesPatrol ? Tr.t(" | înlocuiește patrula") : "")));
        }
    }

    /** Creates a work draft from a template: reward is calculated, never hand-typed. */
    public void draftFromTemplate(PlayerGateway player, String templateId) {
        if (!draftGate(player)) return;
        var t = templateStore().get(templateId);
        if (t == null || !t.enabled) {
            player.refuse("straja.mission.template_gone", "straja.remedy.ask_comisar");
            return;
        }
        int reward = calculatedReward(t);
        var store = store();
        var draft = new MissionDraft();
        draft.issuer = player.name();
        draft.issuerUuid = player.uuid() == null ? "" : player.uuid().toString();
        draft.objective = t.objective.substring(0, Math.min(t.objective.length(), ctx.policies().envelopeMaxBodyLength));
        draft.minutes = t.deadlineMinutes;
        draft.reward = reward;
        draft.xpReward = derivedXp((int) Math.ceil(t.estimatedHours * 60));
        draft.minimumRank = t.minRank;
        draft.maxAssignees = t.maxPaidParticipants;
        draft.maxCopies = Math.max(1, Math.min(t.maxPaidParticipants, ctx.policies().missionMaxCopiesPerDraft));
        draft.rewardPool = Math.min(ctx.policies().missionMaxRewardPool, reward * draft.maxCopies);
        draft.rewardCommitted = 0;
        draft.remainingRewardPool = draft.rewardPool;
        draft.startAt = now();
        draft.startLabel = "acum";
        draft.issuedCount = 0;
        draft.templateId = t.id;
        draft.estimatedHours = t.estimatedHours;
        draft.risk = t.risk;
        draft.supersedesPatrol = t.supersedesPatrol;
        store.drafts.put(playerKey(player), draft);
        ctx.missions().write(store);
        player.tell(Tr.t("Ordin din șablonul %s „%s”: %s B/participant (rang %s × %s h × risc %s), buget "
                + "%s B. Ajustează bugetul la secretară dacă e nevoie, apoi semnează și sigilează.", t.id,
                t.name, reward, ctx.policies().rankName(t.minRank), num(t.estimatedHours), num(t.risk),
                draft.rewardPool));
    }

    /**
     * Adjusts a template draft's budget fields. An explicit reward above
     * calculated × (1 + margin) requires a reason and is audited.
     */
    public void draftAdjust(PlayerGateway player, String hoursRaw, String riskRaw,
                            String rewardRaw, String reason) {
        if (!draftGate(player)) return;
        var store = store();
        var draft = draft(player, store);
        if (draft == null || draft.templateId.isEmpty()) {
            player.refuse("straja.mission.budget_template_only", "straja.remedy.fix_retry");
            return;
        }
        if (draft.issuedCount > 0) {
            player.refuse("straja.mission.budget_locked", "straja.remedy.fix_retry");
            return;
        }
        double hours = parsePositive(hoursRaw, -1);
        double risk = parsePositive(riskRaw, -1);
        if (hours <= 0 || hours > 24 || risk <= 0 || risk > 10) {
            player.refuse("straja.mission.hours_risk_invalid", "straja.remedy.fix_retry");
            return;
        }
        int calculated = MissionBudget.perParticipant(
                ctx.policies().salaryPerHour(draft.minimumRank), hours, risk);
        int reward = calculated;
        String trimmedReason = reason == null ? "" : reason.trim();
        int explicit = (int) parsePositive(rewardRaw, -1);
        if (explicit >= 0) {
            if (!rewardValid(explicit)) {
                player.refuse("straja.mission.reward_invalid", "straja.remedy.fix_retry", ctx.policies().missionMaxReward);
                return;
            }
            int limit = (int) Math.ceil(calculated * (1.0 + ctx.policies().missionRewardOverrideMargin));
            if (explicit > limit) {
                if (trimmedReason.isEmpty()) {
                    player.refuse("straja.mission.reward_over_limit", "straja.remedy.fix_retry", limit);
                    return;
                }
                audit.record(AuditActions.MISSION_REWARD_OVERRIDE, player.name(),
                        player.uuid() == null ? "" : player.uuid().toString(),
                        draft.templateId, "", AuditResults.OVERRIDDEN,
                        "calculated=" + calculated + " requested=" + explicit
                                + " reason=" + trimmedReason);
            }
            reward = explicit;
        }
        draft.estimatedHours = hours;
        draft.risk = risk;
        draft.reward = reward;
        draft.xpReward = derivedXp((int) Math.ceil(hours * 60));
        draft.rewardPool = Math.min(ctx.policies().missionMaxRewardPool, reward * draft.maxCopies);
        draft.remainingRewardPool = Math.max(0, draft.rewardPool - draft.rewardCommitted);
        draft.overrideReason = explicit > calculated ? trimmedReason : "";
        draft.signedBy = "";
        draft.signedAt = null;
        draft.packagedAt = null;
        ctx.missions().write(store);
        player.tell(Tr.t("Buget ajustat: %s B/participant (calculat %s B), fond %s B. Semnează și "
                + "sigilează din nou.", reward, calculated, draft.rewardPool));
    }

    private static double parsePositive(String raw, double fallback) {
        if (raw == null || raw.isBlank() || "-".equals(raw.trim())) return fallback;
        try {
            return Double.parseDouble(raw.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    // ------------------------------------------------------------ §13 template administration (commissioner)

    private boolean templateAuthority(PlayerGateway player) {
        if (!players.isCommissioner(player)) {
            player.refuse("straja.mission.templates_comisar", "straja.remedy.ask_comisar");
            return false;
        }
        return true;
    }

    public void templateListAll(PlayerGateway player) {
        if (!templateAuthority(player)) return;
        var all = new ArrayList<>(templateStore().templates.values());
        all.sort((a, b) -> a.id.compareTo(b.id));
        if (all.isEmpty()) {
            player.refuse("straja.mission.templates_empty", "straja.remedy.ask_comisar");
            return;
        }
        for (var t : all) {
            player.tell(Tr.t("%s „%s” — %s × %s h × risc %s | max %s | termen %s min | %s%s", t.id, t.name,
                    ctx.policies().rankName(t.minRank), num(t.estimatedHours), num(t.risk),
                    t.maxPaidParticipants, t.deadlineMinutes, (t.enabled ? Tr.t("activ") : Tr.t("dezactivat")),
                    (t.supersedesPatrol ? Tr.t(" | înlocuiește patrula") : "")));
        }
    }

    public void templateCreate(PlayerGateway player, String name, int minRank, double hours,
                               double risk, int maxPaid, int deadlineMinutes, String objective,
                               boolean supersedesPatrol) {
        if (!templateAuthority(player)) return;
        Denied problem = templateProblem(name, minRank, hours, risk, maxPaid, deadlineMinutes, objective);
        if (problem != null) {
            player.refuse(problem.key(), "straja.remedy.fix_retry", problem.args());
            return;
        }
        var store = templateStore();
        var t = new MissionTemplate();
        t.id = "T" + store.nextId++;
        t.name = name.trim();
        t.minRank = minRank;
        t.estimatedHours = hours;
        t.risk = risk;
        t.maxPaidParticipants = maxPaid;
        t.deadlineMinutes = deadlineMinutes;
        t.objective = objective.trim();
        t.supersedesPatrol = supersedesPatrol;
        t.createdAt = t.updatedAt = now();
        store.templates.put(t.id, t);
        ctx.missionTemplates().write(store);
        audit.record(AuditActions.MISSION_TEMPLATE_CREATE, player.name(),
                player.uuid() == null ? "" : player.uuid().toString(), t.id, "", AuditResults.CREATED, t.name);
        player.tell(Tr.t("Șablon %s „%s” creat — %s B/participant la salariul curent.", t.id, t.name,
                calculatedReward(t)));
    }

    public void templateSet(PlayerGateway player, String id, String field, String value) {
        if (!templateAuthority(player)) return;
        var store = templateStore();
        var t = store.get(id);
        if (t == null) {
            player.refuse("straja.mission.template_missing", "straja.remedy.fix_retry", id);
            return;
        }
        String f = PlayerService.canon(field);
        String v = value == null ? "" : value.trim();
        switch (f) {
            case "name" -> {
                if (v.isEmpty() || v.length() > 60) { player.refuse("straja.mission.name_invalid", "straja.remedy.fix_retry"); return; }
                t.name = v;
            }
            case "minrank" -> {
                int r;
                try { r = Integer.parseInt(v); } catch (NumberFormatException e) { player.refuse("straja.mission.min_rank_range", "straja.remedy.fix_retry"); return; }
                if (r < 1 || r > 4) { player.refuse("straja.mission.min_rank_range", "straja.remedy.fix_retry"); return; }
                t.minRank = r;
            }
            case "hours" -> {
                double h = parsePositive(v, -1);
                if (h <= 0 || h > 24) { player.refuse("straja.mission.hours_invalid", "straja.remedy.fix_retry"); return; }
                t.estimatedHours = h;
            }
            case "risk" -> {
                double r = parsePositive(v, -1);
                if (r <= 0 || r > 10) { player.refuse("straja.mission.risk_invalid", "straja.remedy.fix_retry"); return; }
                t.risk = r;
            }
            case "participants" -> {
                int p;
                try { p = Integer.parseInt(v); } catch (NumberFormatException e) { player.refuse("straja.mission.slots_bad", "straja.remedy.fix_retry"); return; }
                if (p < 1 || p > ctx.policies().missionMaxAssignees) {
                    player.refuse("straja.mission.paid_slots_invalid", "straja.remedy.fix_retry", ctx.policies().missionMaxAssignees);
                    return;
                }
                t.maxPaidParticipants = p;
            }
            case "deadline" -> {
                int m;
                try { m = Integer.parseInt(v); } catch (NumberFormatException e) { player.refuse("straja.mission.term_bad", "straja.remedy.fix_retry"); return; }
                if (!timeValid(m)) {
                    player.refuse("straja.mission.term_range", "straja.remedy.fix_retry", ctx.policies().missionMinMinutes, ctx.policies().missionMaxMinutes);
                    return;
                }
                t.deadlineMinutes = m;
            }
            case "objective" -> {
                if (v.isEmpty() || v.length() > ctx.policies().envelopeMaxBodyLength) {
                    player.refuse("straja.mission.objective_length", "straja.remedy.fix_retry", ctx.policies().envelopeMaxBodyLength);
                    return;
                }
                if (!goalValid(player, v)) return;
                t.objective = v;
            }
            case "supersedespatrol" -> t.supersedesPatrol = "da".equals(v) || "true".equals(v) || "yes".equals(v);
            default -> {
                player.refuse("straja.mission.field_unknown", "straja.remedy.fix_retry");
                return;
            }
        }
        t.updatedAt = now();
        ctx.missionTemplates().write(store);
        audit.record(AuditActions.MISSION_TEMPLATE_SET, player.name(),
                player.uuid() == null ? "" : player.uuid().toString(), t.id, "", AuditResults.UPDATED,
                f + "=" + v);
        player.tell(Tr.t("%s actualizat (%s). Recompensa curentă: %s B/participant.", t.id, f,
                calculatedReward(t)));
    }

    public void templateDuplicate(PlayerGateway player, String id) {
        if (!templateAuthority(player)) return;
        var store = templateStore();
        var src = store.get(id);
        if (src == null) {
            player.refuse("straja.mission.template_missing", "straja.remedy.fix_retry", id);
            return;
        }
        var t = new MissionTemplate();
        t.id = "T" + store.nextId++;
        t.name = Tr.t("%s (copie)", src.name);
        t.minRank = src.minRank;
        t.estimatedHours = src.estimatedHours;
        t.risk = src.risk;
        t.maxPaidParticipants = src.maxPaidParticipants;
        t.deadlineMinutes = src.deadlineMinutes;
        t.objective = src.objective;
        t.supersedesPatrol = src.supersedesPatrol;
        t.enabled = false;
        t.createdAt = t.updatedAt = now();
        store.templates.put(t.id, t);
        ctx.missionTemplates().write(store);
        audit.record(AuditActions.MISSION_TEMPLATE_DUPLICATE, player.name(),
                player.uuid() == null ? "" : player.uuid().toString(), t.id, "", AuditResults.DUPLICATED,
                "from=" + src.id);
        player.tell(Tr.t("Copiat în %s (dezactivat — activează-l după ajustări).", t.id));
    }

    public void templateSetEnabled(PlayerGateway player, String id, boolean enabled) {
        if (!templateAuthority(player)) return;
        var store = templateStore();
        var t = store.get(id);
        if (t == null) {
            player.refuse("straja.mission.template_missing", "straja.remedy.fix_retry", id);
            return;
        }
        t.enabled = enabled;
        t.updatedAt = now();
        ctx.missionTemplates().write(store);
        audit.record(AuditActions.MISSION_TEMPLATE_ENABLE, player.name(),
                player.uuid() == null ? "" : player.uuid().toString(), t.id, "",
                enabled ? "ENABLED" : "DISABLED", t.name);
        player.tell(t.id + " „" + t.name + "” " + (enabled ? Tr.t("activat") : Tr.t("dezactivat")) + ".");
    }

    private record Denied(String key, Object[] args) {}

    private Denied templateProblem(String name, int minRank, double hours, double risk,
                                   int maxPaid, int deadlineMinutes, String objective) {
        if (name == null || name.isBlank() || name.length() > 60)
            return new Denied("straja.mission.tpl_name", new Object[0]);
        if (minRank < 1 || minRank > 4)
            return new Denied("straja.mission.tpl_rank", new Object[0]);
        if (hours <= 0 || hours > 24)
            return new Denied("straja.mission.tpl_hours", new Object[0]);
        if (risk <= 0 || risk > 10)
            return new Denied("straja.mission.tpl_risk", new Object[0]);
        if (maxPaid < 1 || maxPaid > ctx.policies().missionMaxAssignees)
            return new Denied("straja.mission.tpl_max_paid", new Object[]{ctx.policies().missionMaxAssignees});
        if (!timeValid(deadlineMinutes))
            return new Denied("straja.mission.tpl_deadline",
                    new Object[]{ctx.policies().missionMinMinutes, ctx.policies().missionMaxMinutes});
        if (objective == null || objective.isBlank() || objective.length() > ctx.policies().envelopeMaxBodyLength)
            return new Denied("straja.mission.tpl_objective", new Object[]{ctx.policies().envelopeMaxBodyLength});
        if (parse(objective).error() != null)
            return new Denied(parse(objective).error(), new Object[0]);
        return null;
    }

    // ------------------------------------------------------------ issue

    /** Quick/secretary create: declares and delivers a mission in one step. */
    public void createMission(PlayerGateway issuer, PlayerGateway target, int minutes,
                              String objective, int reward) {
        if (!ctx.policies().missionQuickCreateEnabled
                || (ctx.policies().missionQuickCreateLocalOnly && !ctx.policies().isLocalEnvironment())) {
            issuer.refuse("straja.mission.quick_off", "straja.remedy.ask_comisar");
            return;
        }
        if (!missionAuthority(issuer)) {
            issuer.refuse("straja.mission.declare_rank", "straja.remedy.ask_comisar");
            return;
        }
        if (target == null) {
            issuer.refuse("straja.common.target_offline", "straja.remedy.wait");
            return;
        }
        if (!atSecretary(issuer)) {
            issuer.refuse("straja.mission.declare_secretary", "straja.remedy.secretary");
            return;
        }
        int minimumRank = ctx.policies().missionDefaultMinimumRank;
        int maxAssignees = 1;
        if (!scopeValid(issuer, minimumRank, maxAssignees)) return;
        if (!targetAllowed(issuer, target)) return;
        if (players.state(target.uuid()).rank < minimumRank) {
            issuer.refuse("straja.mission.recipient_below_min", "straja.remedy.fix_retry", ctx.policies().rankName(minimumRank));
            return;
        }
        if (!timeValid(minutes) || objective == null || objective.isBlank()) {
            issuer.refuse("straja.mission.time_range", "straja.remedy.fix_retry", ctx.policies().missionMinMinutes, ctx.policies().missionMaxMinutes);
            return;
        }
        if (!goalValid(issuer, objective)) return;
        if (!rewardValid(reward)) {
            issuer.refuse("straja.mission.reward_invalid", "straja.remedy.fix_retry", ctx.policies().missionMaxReward);
            return;
        }
        var store = store();
        if (openCountFor(target, store) >= ctx.policies().missionMaxActivePerPlayer) {
            issuer.refuse("straja.mission.target_busy", "straja.remedy.wait");
            return;
        }
        var budget = reserveIssuerBudget(store, issuer, reward);
        if (!budget.ok()) {
            issuer.refuse("straja.mission.budget_exhausted", "straja.remedy.wait", budget.used(), budget.limit());
            ctx.missions().write(store);
            return;
        }
        long createdAt = now();
        var mission = new Mission();
        mission.id = store.nextMissionId();
        mission.issuer = issuer.name();
        mission.issuerUuid = issuer.uuid() == null ? "" : issuer.uuid().toString();
        mission.issuerRank = players.state(issuer.uuid()).rank;
        mission.target = target.name();
        mission.targetUuid = target.uuid() == null ? "" : target.uuid().toString();
        var identity = new Mission.Identity(mission.targetUuid, mission.target, createdAt);
        mission.assignees.add(identity);
        mission.invited.add(identity);
        mission.minimumRank = minimumRank;
        mission.maxAssignees = maxAssignees;
        applyObjective(mission, objective);
        mission.minutes = minutes;
        mission.reward = reward;
        mission.xpReward = derivedXp(minutes);
        mission.rewardStatus = reward > 0 ? "PENDING" : "NONE";
        mission.rewardPayoutId = "mission:" + mission.id + ":reward";
        mission.issuerBudgetKey = budget.key();
        mission.issuerBudgetAmount = reward;
        mission.issuerBudgetStatus = reward > 0 ? "RESERVED" : "NONE";
        mission.startAt = createdAt;
        mission.startLabel = "acum";
        mission.createdAt = createdAt;
        mission.dueAt = createdAt + (long) minutes * MINUTE_MS;
        mission.status = "ISSUED";
        mission.origin = "SECRETARY";
        // Persist before the external effect: a failed or crashed delivery never loses the mission.
        store.missions.add(mission);
        ctx.missions().write(store);

        var delivery = deliver(issuer, target, mission);
        mission.delivery = delivery.mode().name();
        ctx.missions().write(store);
        audit.record(AuditActions.MISSION_CREATE_QUICK, issuer.name(), mission.issuerUuid,
                target.name(), mission.targetUuid,
                delivery.succeeded() ? AuditResults.SUCCESS : AuditResults.FAILED, delivery.mode().name() + " missionId=" + mission.id);

        if (!delivery.succeeded()) {
            releaseIssuerBudget(store, mission);
            ctx.missions().write(store);
            target.refuse("straja.mission.delivery_fail", "straja.remedy.ask_comisar", mission.id);
        } else {
            target.tell(Tr.t("Ai primit misiunea #%s de la %s. Deschide ordinul primit și alege Acceptă "
                    + "sau Refuză.", mission.id, mission.issuer));
            if (delivery.mode() == DeliveryProvider.Mode.DELIVERED
                    || delivery.mode() == DeliveryProvider.Mode.PENDING_MAILBOX) {
                target.tell(Tr.t("Scrisoarea misiunii a fost trimisă prin poștă."));
            }
        }
        issuer.tell(Tr.t("Misiune emisă: %s. Livrare: %s.", summary(mission), delivery.mode()));
    }

    /** Carnet flow: hand the signed+sealed draft to a subordinate. */
    public boolean give(PlayerGateway issuer, PlayerGateway target) {
        if (!missionAuthority(issuer)) {
            issuer.refuse("straja.mission.declare_rank", "straja.remedy.ask_comisar");
            return false;
        }
        if (!hasCarnet(issuer)) {
            issuer.refuse("straja.mission.hold_ledger", "straja.remedy.fix_retry");
            return false;
        }
        if (!atSecretary(issuer)) {
            issuer.refuse("straja.mission.submit_secretary", "straja.remedy.secretary");
            return false;
        }
        var store = store();
        var draft = draft(issuer, store);
        if (draft == null || draft.objective.isEmpty() || !timeValid(draft.minutes)
                || !rewardValid(draft.reward) || draft.startAt <= 0 || draft.packagedAt == null
                || draft.signedBy.isEmpty()) {
            issuer.refuse("straja.mission.no_complete_order", "straja.remedy.retry");
            return false;
        }
        if (draft.startAt + (long) draft.minutes * MINUTE_MS <= now()) {
            issuer.refuse("straja.mission.order_expired", "straja.remedy.retry");
            return false;
        }
        if (target == null || PlayerService.canon(target.name()).equals(PlayerService.canon(issuer.name()))) {
            issuer.refuse("straja.mission.handoff_self", "straja.remedy.fix_retry");
            return false;
        }
        if (!targetAllowed(issuer, target)) return false;
        if (!scopeValid(issuer, draft.minimumRank, draft.maxAssignees)) return false;
        if (players.state(target.uuid()).rank < draft.minimumRank) {
            issuer.refuse("straja.mission.recipient_below_min", "straja.remedy.fix_retry", ctx.policies().rankName(draft.minimumRank));
            return false;
        }
        if (openCountFor(target, store) >= ctx.policies().missionMaxActivePerPlayer) {
            issuer.refuse("straja.mission.target_busy", "straja.remedy.wait");
            return false;
        }
        if (draft.issuedCount >= draft.maxCopies) {
            issuer.refuse("straja.mission.order_copies", "straja.remedy.fix_retry", draft.maxCopies);
            return false;
        }
        if (draft.reward > 0 && draft.remainingRewardPool < draft.reward) {
            issuer.refuse("straja.mission.order_funds", "straja.remedy.wait", draft.remainingRewardPool);
            return false;
        }

        var budget = reserveIssuerBudget(store, issuer, draft.reward);
        if (!budget.ok()) {
            issuer.refuse("straja.mission.budget_exhausted", "straja.remedy.wait", budget.used(), budget.limit());
            ctx.missions().write(store);
            return false;
        }

        long createdAt = now();
        var mission = new Mission();
        mission.id = store.nextMissionId();
        mission.issuer = issuer.name();
        mission.issuerUuid = issuer.uuid() == null ? "" : issuer.uuid().toString();
        mission.issuerRank = players.state(issuer.uuid()).rank;
        mission.target = target.name();
        mission.targetUuid = target.uuid() == null ? "" : target.uuid().toString();
        var identity = new Mission.Identity(mission.targetUuid, mission.target, createdAt);
        mission.assignees.add(identity);
        mission.invited.add(identity);
        mission.minimumRank = draft.minimumRank;
        mission.maxAssignees = draft.maxAssignees;
        mission.openRecruitment = draft.openRecruitment;
        applyObjective(mission, draft.objective);
        mission.minutes = draft.minutes;
        mission.reward = draft.reward;
        mission.xpReward = draft.xpReward;
        mission.rewardStatus = draft.reward > 0 ? "PENDING" : "NONE";
        mission.rewardPayoutId = "mission:" + mission.id + ":reward";
        mission.rewardPool = draft.rewardPool;
        mission.copyIndex = draft.issuedCount + 1;
        mission.startAt = draft.startAt;
        mission.startLabel = draft.startLabel;
        mission.createdAt = createdAt;
        mission.dueAt = draft.startAt + (long) draft.minutes * MINUTE_MS;
        mission.status = "ISSUED";
        mission.signedBy = draft.signedBy;
        mission.signedAt = draft.signedAt;
        mission.packagedAt = draft.packagedAt;
        mission.delivery = "PENDING_PACKAGE";
        mission.origin = "CARNET";
        mission.templateId = draft.templateId;
        mission.supersedesPatrol = draft.supersedesPatrol;
        mission.draftKey = playerKey(issuer);
        mission.issuerBudgetKey = budget.key();
        mission.issuerBudgetAmount = draft.reward;
        mission.issuerBudgetStatus = draft.reward > 0 ? "RESERVED" : "NONE";
        int previousIssued = draft.issuedCount;
        int previousCommitted = draft.rewardCommitted;
        int previousRemaining = draft.remainingRewardPool;
        draft.issuedCount += 1;
        draft.rewardCommitted += draft.reward;
        draft.remainingRewardPool = Math.max(0, draft.remainingRewardPool - draft.reward);
        // Persist before external effects: a failed or crashed delivery never
        // loses the mission or leaks the reserved reward budget.
        store.missions.add(mission);
        ctx.missions().write(store);

        // Physical hand-over: the sealed order book page goes to the target's inventory.
        var orderItem = new ItemSpec(ORDER_BOOK, 1, Map.of(
                "StrajaMissionId", mission.id,
                "StrajaMissionSignedBy", mission.signedBy), null)
                .named(Tr.t("Ordin sigilat #%s", mission.id));

        // Preflight the hand-over, then deliver the physical order first: the
        // inventory is the only step we can verify locally, so it must happen
        // before the Envelope package (an external, non-atomic side effect).
        var targetInventory = target.inventory();
        if (targetInventory == null || !targetInventory.canReceive(List.of(orderItem))) {
            failGive(store, mission, draft, previousIssued, previousCommitted, previousRemaining,
                    "inventory_delivery_failed", issuer, target);
            return false;
        }
        if (!target.giveVerified(orderItem)) {
            failGive(store, mission, draft, previousIssued, previousCommitted, previousRemaining,
                    "inventory_delivery_failed", issuer, target);
            return false;
        }
        var contents = List.of(new ItemSpec("envelope:letter", 1, Map.of(), null));
        var packageResult = ctx.delivery().sendPackage(issuer, mission.target,
                contents, envelopeBody(mission));
        if (!packageResult.succeeded()) {
            // The sealed order is already in the target's hands and the mission
            // is live; only the Envelope copy is missing. Keep a durable
            // pending state so the issuer can retry with `mission resend`.
            mission.delivery = "PACKAGE_PENDING";
            mission.deliveryError = "envelope_package_failed";
            ctx.missions().write(store);
            audit.record(AuditActions.MISSION_GIVE, issuer.name(), mission.issuerUuid,
                    target.name(), mission.targetUuid, AuditResults.PARTIAL,
                    "order_delivered_package_pending missionId=" + mission.id);
            target.tell(Tr.t("Ai primit un ordin sigilat de la %s. Deschide ordinul și alege Acceptă "
                    + "pentru misiunea #%s.", mission.issuer, mission.id));
            issuer.refuse("straja.mission.envelope_fail", "straja.remedy.ask_comisar", mission.id);
            return true;
        }
        mission.delivery = "ENVELOPE_PACKAGE";
        draft.lastMissionId = mission.id;
        ctx.missions().write(store);
        audit.record(AuditActions.MISSION_GIVE, issuer.name(), mission.issuerUuid,
                target.name(), mission.targetUuid, AuditResults.SUCCESS, "envelope_package_delivered" + " missionId=" + mission.id);
        target.tell(Tr.t("Ai primit un ordin sigilat de la %s, cu o copie prin poștă. Deschide-l și alege "
                + "Acceptă pentru misiunea #%s.", mission.issuer, mission.id));
        issuer.tell(Tr.t("Ordinul #%s a fost semnat, sigilat și predat lui %s. Carnetul rămâne disponibil "
                + "pentru următoarea predare.", mission.id, mission.target));
        return true;
    }

    /** Rolls a persisted carnet mission back to a durable FAILED state. */
    private void failGive(MissionStore store, Mission mission, MissionDraft draft,
                          int issued, int committed, int remaining, String error,
                          PlayerGateway issuer, PlayerGateway target) {
        releaseIssuerBudget(store, mission);
        draft.issuedCount = issued;
        draft.rewardCommitted = committed;
        draft.remainingRewardPool = remaining;
        mission.status = "DELIVERY_FAILED";
        mission.failedAt = now();
        mission.delivery = "FAILED";
        mission.deliveryError = error;
        ctx.missions().write(store);
        audit.record(AuditActions.MISSION_GIVE, issuer.name(), mission.issuerUuid,
                target.name(), mission.targetUuid, AuditResults.FAILED, error + " missionId=" + mission.id);
        issuer.refuse("straja.mission.packet_fail", "straja.remedy.ask_comisar");
    }

    /**
     * Retries the Envelope package for a mission whose physical order was
     * delivered but whose package send failed (delivery = PACKAGE_PENDING).
     * Issuer or commissioner only; safe to repeat — succeeds at most once.
     */
    public boolean resendPackage(PlayerGateway actor, String id) {
        var store = store();
        var mission = store.find(id);
        if (mission == null || !"PACKAGE_PENDING".equals(mission.delivery)) {
            actor.refuse("straja.mission.no_pending_packet", "straja.remedy.retry");
            return false;
        }
        if (!issuerMatches(actor, mission) && !players.isCommissioner(actor)) {
            actor.refuse("straja.mission.resend_auth", "straja.remedy.ask_comisar");
            return false;
        }
        var contents = List.of(new ItemSpec("envelope:letter", 1, Map.of(), null));
        var packageResult = ctx.delivery().sendPackage(actor, mission.target,
                contents, envelopeBody(mission));
        if (!packageResult.succeeded()) {
            audit.record(AuditActions.MISSION_RESEND_PACKAGE, actor.name(), actor.uuid() == null ? "" : actor.uuid().toString(),
                    mission.target, mission.targetUuid, AuditResults.FAILED,
                    "envelope_package_retry_failed missionId=" + mission.id);
            actor.refuse("straja.mission.packet_blocked", "straja.remedy.wait", mission.id);
            return false;
        }
        mission.delivery = "ENVELOPE_PACKAGE";
        mission.deliveryError = "";
        ctx.missions().write(store);
        audit.record(AuditActions.MISSION_RESEND_PACKAGE, actor.name(), actor.uuid() == null ? "" : actor.uuid().toString(),
                mission.target, mission.targetUuid, AuditResults.SUCCESS, "envelope_package_delivered missionId=" + mission.id);
        notify(mission.target, Tr.t("Scrisoarea misiunii #%s a fost trimisă prin poștă.", mission.id));
        actor.tell(Tr.t("Pachetul pentru misiunea #%s a fost trimis prin poștă.", mission.id));
        return true;
    }

    private DeliveryProvider.Outcome deliver(PlayerGateway issuer, PlayerGateway target, Mission mission) {
        if (!ctx.policies().envelopeEnabled || !ctx.delivery().available()) {
            if (!ctx.policies().envelopeFallbackToChat) {
                return DeliveryProvider.Outcome.failed("envelope_disabled");
            }
            return new DeliveryProvider.Outcome(DeliveryProvider.Mode.CHAT_FALLBACK, "");
        }
        String body = Tr.t("Misiune #%s\n\n%s\n\nTimp alocat: %s minute.\nEmisă de: %s.", mission.id,
                mission.objective, mission.minutes, mission.issuer);
        return ctx.delivery().sendLetter(issuer, mission.target, Tr.t("Ordin de misiune #%s", mission.id), body);
    }

    private String envelopeBody(Mission mission) {
        String prefix = Tr.t("ORDIN DE MISIUNE #%s\n\nDestinatar: %s\nObiectiv: ", mission.id, mission.target);
        String suffix = Tr.t("\nTimp estimativ: %s minute\nRecompensă: %s monede\nRang minim: "
                + "%s\nParticipanți: maximum %s\nÎncepere: %s\nSemnat de: %s", mission.minutes,
                mission.reward, ctx.policies().rankName(mission.minimumRank), mission.maxAssignees,
                Tr.t(mission.startLabel), mission.signedBy);
        int room = Math.max(0, ctx.policies().envelopeMaxBodyLength - prefix.length() - suffix.length());
        return prefix + mission.objective.substring(0, Math.min(mission.objective.length(), room)) + suffix;
    }

    // ------------------------------------------------------------ participant flow

    /**
     * Read-only projection for native surfaces. Derives only what the freshly
     * loaded store already contains — malformed legacy lists degrade to empty
     * and claim data is never materialized here.
     */
    @Override
    public List<AvailableAction> availableActions(PlayerGateway player) {
        var store = store();
        long now = now();
        List<AvailableAction> actions = new ArrayList<>();
        if (missionAuthority(player)) {
            actions.add(new AvailableAction(Action.GET_CARNET, ""));
            if (hasCarnet(player)) {
                actions.add(new AvailableAction(Action.DRAFT_WRITE, ""));
                actions.add(new AvailableAction(Action.TEMPLATE_LIST, ""));
                for (var t : templateStore().enabled()) {
                    actions.add(new AvailableAction(Action.ISSUE_TEMPLATE, t.id));
                }
            }
            var draft = draft(player, store);
            if (draft != null) {
                actions.add(new AvailableAction(Action.DRAFT_STATUS, ""));
                actions.add(new AvailableAction(Action.DRAFT_SCOPE, ""));
                if (draft.issuedCount == 0 && !draft.templateId.isEmpty()) {
                    actions.add(new AvailableAction(Action.ADJUST_BUDGET, ""));
                }
                if (draft.objective != null && !draft.objective.isEmpty() && timeValid(draft.minutes)
                        && rewardValid(draft.reward) && draft.startAt > 0) {
                    actions.add(new AvailableAction(Action.DRAFT_SIGN, ""));
                }
                if (draft.signedBy != null && !draft.signedBy.isEmpty()) {
                    actions.add(new AvailableAction(Action.DRAFT_PACKAGE, ""));
                }
            }
        }
        boolean commissioner = players.isCommissioner(player);
        for (Mission mission : store.missions) {
            if (mission == null) continue;
            String status = mission.status == null ? "" : mission.status;
            var assignees = mission.assignees == null ? List.<Mission.Identity>of() : mission.assignees;
            var invited = mission.invited == null ? List.<Mission.Identity>of() : mission.invited;
            var declined = mission.declined == null ? List.<Mission.Identity>of() : mission.declined;
            boolean assigned = assignees.stream().anyMatch(e -> identityMatches(player, e));
            boolean invitedOnly = !assigned
                    && invited.stream().anyMatch(e -> identityMatches(player, e));
            boolean declinedBefore = declined.stream().anyMatch(e -> identityMatches(player, e));
            boolean beforeDue = mission.dueAt > now;
            String id = mission.id == null ? "" : mission.id;
            boolean openEligible = !assigned && !invitedOnly && !declinedBefore
                    && !issuerMatches(player, mission) && mission.openRecruitment
                    && memberJoinable(player, mission);
            if ((invitedOnly || openEligible) && !declinedBefore
                    && ("ISSUED".equals(status) || "ACCEPTED".equals(status))
                    && beforeDue && assignees.size() < mission.maxAssignees) {
                actions.add(new AvailableAction(Action.JOIN, id));
            }
            if ((assigned || invitedOnly) && "ISSUED".equals(status) && beforeDue) {
                actions.add(new AvailableAction(Action.DECLINE, id));
            }
            if (missionAuthority(player) && issuerMatches(player, mission)
                    && ("ISSUED".equals(status) || "ACCEPTED".equals(status))
                    && beforeDue && assignees.size() < mission.maxAssignees) {
                actions.add(new AvailableAction(Action.INVITE, id));
            }
            if (assigned && "ISSUED".equals(status) && mission.startAt <= now && beforeDue) {
                actions.add(new AvailableAction(Action.ACCEPT, id));
            }
            if (assigned && "ACCEPTED".equals(status) && beforeDue) {
                actions.add(new AvailableAction(Action.REPORT, id));
                actions.add(new AvailableAction(Action.FAIL, id));
            }
            if ("REPORTED".equals(status) && beforeDue
                    && (commissioner || (missionAuthority(player) && issuerMatches(player, mission)))) {
                actions.add(new AvailableAction(Action.COMPLETE, id));
            }
            if (assigned && "COMPLETED".equals(status) && claimableReward(player, mission)) {
                actions.add(new AvailableAction(Action.CLAIM_REWARD, id));
            }
            if (commissioner && "COMPLETED".equals(status) && recoverableClaims(mission)) {
                actions.add(new AvailableAction(Action.RECOVER_REWARD, id));
            }
        }
        return List.copyOf(actions);
    }

    private boolean claimableReward(PlayerGateway player, Mission mission) {
        if (mission.reward <= 0) return false;
        var claims = mission.rewardClaims == null
                ? Map.<String, Mission.RewardClaim>of() : mission.rewardClaims;
        var claim = claims.get(playerKey(player));
        if (claim != null) {
            return claim.amount > 0
                    && ("PENDING".equals(claim.status) || "PAYMENT_FAILED".equals(claim.status));
        }
        // Claims materialize lazily at claim time; fall back to the persisted
        // mission-level status instead of mutating state for a read.
        return "PENDING".equals(mission.rewardStatus)
                || "PAYMENT_FAILED".equals(mission.rewardStatus);
    }

    private static boolean recoverableClaims(Mission mission) {
        var claims = mission.rewardClaims == null
                ? Map.<String, Mission.RewardClaim>of() : mission.rewardClaims;
        for (var claim : claims.values()) {
            if (claim != null && ("PENDING".equals(claim.status)
                    || "PAYMENT_FAILED".equals(claim.status))) return true;
        }
        return claims.isEmpty() && ("PENDING".equals(mission.rewardStatus)
                || "PAYMENT_FAILED".equals(mission.rewardStatus));
    }

    @Override
    public boolean issueDraft(PlayerGateway issuer, PlayerGateway target) {
        return give(issuer, target);
    }

    public void list(PlayerGateway player) {
        var all = store().missions;
        boolean commissioner = players.isCommissioner(player);
        List<Mission> visible = new ArrayList<>();
        for (Mission m : all) {
            if (commissioner || targetMatches(player, m) || issuerMatches(player, m)
                    || invitedMatches(player, m)
                    || (m.openRecruitment && m.isOpen()
                            && !issuerMatches(player, m) && memberJoinable(player, m))) {
                visible.add(m);
            }
        }
        if (visible.isEmpty()) {
            player.refuse("straja.mission.none_visible", "straja.remedy.wait");
            return;
        }
        visible.stream().skip(Math.max(0, visible.size() - 20)).forEach(m ->
                player.tell(summary(m) + (m.isOpen() ? Tr.t(" | termen: %s", pretty(m.dueAt)) : "")));
    }

    public boolean invite(PlayerGateway issuer, String id, PlayerGateway target) {
        if (!missionAuthority(issuer)) {
            issuer.refuse("straja.mission.declare_rank", "straja.remedy.ask_comisar");
            return false;
        }
        var store = store();
        var mission = store.find(id);
        if (mission == null || !issuerMatches(issuer, mission)) {
            issuer.refuse("straja.mission.invite_owner", "straja.remedy.fix_retry");
            return false;
        }
        if (!"ISSUED".equals(mission.status) && !"ACCEPTED".equals(mission.status)) {
            issuer.refuse("straja.mission.join_closed", "straja.remedy.retry", mission.status);
            return false;
        }
        if (mission.assignees.size() >= mission.maxAssignees) {
            issuer.refuse("straja.mission.limit_arg", "straja.remedy.wait", mission.maxAssignees);
            return false;
        }
        if (target == null || PlayerService.canon(target.name()).equals(PlayerService.canon(issuer.name()))) {
            issuer.refuse("straja.mission.participant_invalid", "straja.remedy.fix_retry");
            return false;
        }
        if (!targetAllowed(issuer, target)) return false;
        if (players.state(target.uuid()).rank < mission.minimumRank) {
            issuer.refuse("straja.mission.participant_rank", "straja.remedy.instructor", ctx.policies().rankName(mission.minimumRank));
            return false;
        }
        if (targetMatches(target, mission) || invitedMatches(target, mission)) {
            issuer.refuse("straja.mission.already_invited", "straja.remedy.retry");
            return false;
        }
        if (declinedMatches(target, mission)) {
            issuer.refuse("straja.mission.reinvite_declined", "straja.remedy.fix_retry");
            return false;
        }
        if (openCountFor(target, store) >= ctx.policies().missionMaxActivePerPlayer) {
            issuer.refuse("straja.mission.participant_busy", "straja.remedy.wait");
            return false;
        }
        mission.invited.add(new Mission.Identity(
                target.uuid() == null ? "" : target.uuid().toString(), target.name(), now()));
        ctx.missions().write(store);
        audit.record(AuditActions.MISSION_INVITE, issuer.name(), issuer.uuid().toString(),
                target.name(), mission.targetUuid, AuditResults.SUCCESS, "invited" + " missionId=" + mission.id);
        target.tell(Tr.t("Ai fost invitat în misiunea #%s de %s. Prezintă-te la secretară și confirmă "
                + "participarea la ordinul primit.", mission.id, mission.issuer));
        issuer.tell(Tr.t("%s a fost invitat în misiunea #%s.", target.name(), mission.id));
        return true;
    }

    @Override
    public boolean inviteByName(PlayerGateway issuer, String missionId, String targetName) {
        if (targetName == null || targetName.isBlank()) {
            issuer.refuse("straja.mission.participant_invalid", "straja.remedy.fix_retry");
            return false;
        }
        var target = ctx.server().findPlayer(targetName.trim());
        if (target == null) {
            issuer.refuse("straja.common.target_offline", "straja.remedy.wait");
            return false;
        }
        return invite(issuer, missionId, target);
    }

    public boolean join(PlayerGateway player, String id) {
        if (!guardActive(player, Tr.t("intra într-o misiune"))) return false;
        var store = store();
        var mission = store.find(id);
        if (mission == null || (!invitedMatches(player, mission) && !targetMatches(player, mission)
                && !mission.openRecruitment)) {
            player.refuse("straja.mission.not_invited", "straja.remedy.retry");
            return false;
        }
        if (issuerMatches(player, mission)) {
            player.refuse("straja.mission.participant_invalid", "straja.remedy.fix_retry");
            return false;
        }
        if (mission.dueAt <= now()) {
            expire(store, mission);
            player.refuse("straja.mission.expired", "straja.remedy.retry");
            return false;
        }
        if (openCountFor(player, store) >= ctx.policies().missionMaxActivePerPlayer) {
            player.refuse("straja.mission.participant_busy", "straja.remedy.wait");
            return false;
        }
        if (declinedMatches(player, mission)) {
            player.refuse("straja.mission.already_declined", "straja.remedy.retry");
            return false;
        }
        if (targetMatches(player, mission)) {
            player.refuse("straja.mission.already_member", "straja.remedy.retry", mission.id);
            return false;
        }
        if (!"ISSUED".equals(mission.status) && !"ACCEPTED".equals(mission.status)) {
            player.refuse("straja.mission.join_closed", "straja.remedy.retry", mission.status);
            return false;
        }
        if (mission.assignees.size() >= mission.maxAssignees) {
            player.refuse("straja.mission.full", "straja.remedy.wait");
            return false;
        }
        var state = players.state(player.uuid());
        if (state.rank < mission.minimumRank || state.resigned || state.fired
                || state.suspended || state.resignationPending) {
            player.refuse("straja.mission.rank_unmet", "straja.remedy.instructor");
            return false;
        }
        mission.assignees.add(new Mission.Identity(
                player.uuid() == null ? "" : player.uuid().toString(), player.name(), now()));
        ctx.missions().write(store);
        audit.record(AuditActions.MISSION_JOIN, player.name(), player.uuid().toString(),
                mission.issuer, mission.issuerUuid, AuditResults.SUCCESS, "joined" + " missionId=" + mission.id);
        player.tell(Tr.t("Ai intrat în misiunea #%s. Așteaptă acceptarea și lucrează împreună cu ceilalți "
                + "participanți.", mission.id));
        notify(mission.issuer, Tr.t("%s a intrat în misiunea #%s.", Text.STRAJA_PREFIX + player.name(),
                mission.id));
        return true;
    }

    public void accept(PlayerGateway player, String id) {
        if (!guardActive(player, Tr.t("accepta misiuni"))) return;
        var store = store();
        var mission = store.find(id);
        if (mission == null || !targetMatches(player, mission)) {
            player.refuse("straja.mission.not_yours", "straja.remedy.retry");
            return;
        }
        if (!"ISSUED".equals(mission.status)) {
            player.refuse("straja.mission.accept_closed", "straja.remedy.retry", mission.status);
            return;
        }
        if (mission.startAt > now()) {
            player.refuse("straja.mission.accept_from", "straja.remedy.fix_retry", Tr.t(mission.startLabel));
            return;
        }
        if (mission.dueAt <= now()) {
            expire(store, mission);
            player.refuse("straja.mission.expired", "straja.remedy.retry");
            return;
        }
        mission.status = "ACCEPTED";
        mission.acceptedAt = now();
        ctx.missions().write(store);
        audit.record(AuditActions.MISSION_ACCEPT, player.name(), player.uuid().toString(),
                player.name(), player.uuid().toString(), AuditResults.SUCCESS, "accepted" + " missionId=" + mission.id);
        notify(mission.issuer, Tr.t("%sMisiunea #%s a fost acceptată de %s.", Text.STRAJA_PREFIX, mission.id,
                player.name()));
        player.tell(Tr.t("Misiune acceptată: #%s.", mission.id));
    }

    public boolean decline(PlayerGateway player, String id) {
        if (!guardActive(player, Tr.t("refuza misiuni"))) return false;
        var store = store();
        var mission = store.find(id);
        if (mission == null || !targetMatches(player, mission) && !invitedMatches(player, mission)) {
            player.refuse("straja.mission.not_yours", "straja.remedy.retry");
            return false;
        }
        if (!"ISSUED".equals(mission.status)) {
            player.refuse("straja.mission.decline_closed", "straja.remedy.retry", mission.status);
            return false;
        }
        if (mission.dueAt <= now()) {
            expire(store, mission);
            player.refuse("straja.mission.decline_expired", "straja.remedy.retry");
            return false;
        }
        if (!declinedMatches(player, mission)) {
            mission.declined.add(new Mission.Identity(
                    player.uuid() == null ? "" : player.uuid().toString(), player.name(), now()));
        }
        if (mission.assignees.size() > 1 || mission.invited.size() > 1) {
            mission.assignees.removeIf(e -> identityMatches(player, e));
            mission.invited.removeIf(e -> identityMatches(player, e));
            ctx.missions().write(store);
            audit.record(AuditActions.MISSION_DECLINE, player.name(), player.uuid().toString(),
                    player.name(), player.uuid().toString(), AuditResults.SUCCESS, "left_team_mission" + " missionId=" + mission.id);
            notify(mission.issuer, Tr.t("%s a refuzat participarea la misiunea #%s. Misiunea rămâne "
                    + "deschisă pentru ceilalți participanți.", Text.STRAJA_PREFIX + player.name(),
                    mission.id));
            player.tell(Tr.t("Ai refuzat participarea la misiunea #%s.", mission.id));
            return true;
        }
        mission.status = "DECLINED";
        ctx.missions().write(store);
        audit.record(AuditActions.MISSION_DECLINE, player.name(), player.uuid().toString(),
                player.name(), player.uuid().toString(), AuditResults.SUCCESS, "declined" + " missionId=" + mission.id);
        notify(mission.issuer, Tr.t("%sMisiunea #%s a fost refuzată de %s.", Text.STRAJA_PREFIX, mission.id,
                player.name()));
        player.tell(Tr.t("Misiunea #%s a fost refuzată.", mission.id));
        return true;
    }

    public boolean report(PlayerGateway player, String id, String report) {
        if (!guardActive(player, Tr.t("raporta o misiune"))) return false;
        var store = store();
        var mission = store.find(id);
        if (mission == null || !targetMatches(player, mission)) {
            player.refuse("straja.mission.not_yours", "straja.remedy.retry");
            return false;
        }
        if (!"ACCEPTED".equals(mission.status)) {
            player.refuse("straja.mission.report_closed", "straja.remedy.retry", mission.status);
            return false;
        }
        if (mission.dueAt <= now()) {
            expire(store, mission);
            player.refuse("straja.mission.timed_out", "straja.remedy.wait");
            return false;
        }
        if (mission.goal != null) {
            if (!handIn(player, store, mission)) return false;
            if (BOARD_ORIGIN.equals(mission.origin)) {
                finishBoardMission(player, store, mission);
                return true;
            }
            if (report == null || report.isBlank()) report = Tr.t("Obiectiv îndeplinit.");
        }
        if (report == null || report.isBlank()) {
            player.refuse("straja.mission.write_report", "straja.remedy.fix_retry");
            return false;
        }
        mission.status = "REPORTED";
        mission.report = report.substring(0, Math.min(report.length(), ctx.policies().envelopeMaxBodyLength));
        mission.reportedAt = now();
        ctx.missions().write(store);
        audit.record(AuditActions.MISSION_REPORT, player.name(), player.uuid().toString(),
                player.name(), player.uuid().toString(), AuditResults.SUCCESS, "reported" + " missionId=" + mission.id);
        notify(mission.issuer, Tr.t("%sRaport primit pentru misiunea #%s: %s", Text.STRAJA_PREFIX, mission.id,
                mission.report));
        player.tell(Tr.t("Raportul pentru misiunea #%s a fost trimis.", mission.id));
        return true;
    }

    public boolean fail(PlayerGateway player, String id, String reason) {
        if (!guardActive(player, Tr.t("eșua o misiune"))) return false;
        var store = store();
        var mission = store.find(id);
        if (mission == null || !targetMatches(player, mission)) {
            player.refuse("straja.mission.not_yours", "straja.remedy.retry");
            return false;
        }
        if (!"ISSUED".equals(mission.status) && !"ACCEPTED".equals(mission.status)) {
            player.refuse("straja.mission.fail_closed", "straja.remedy.retry", mission.status);
            return false;
        }
        boolean deadlinePassed = mission.dueAt <= now();
        mission.status = "FAILED";
        mission.failedAt = now();
        mission.failureReason = deadlinePassed ? "deadline"
                : (reason == null || reason.isBlank() ? Tr.t("renunțare") : reason.substring(0, Math.min(reason.length(), 240)));
        releaseIssuerBudget(store, mission);
        ctx.missions().write(store);
        audit.record(AuditActions.MISSION_FAIL, player.name(), player.uuid().toString(),
                player.name(), player.uuid().toString(), AuditResults.SUCCESS, mission.failureReason + " missionId=" + mission.id);
        notify(mission.issuer, Tr.t("%sMisiunea #%s a eșuat pentru %s: %s.", Text.STRAJA_PREFIX, mission.id,
                player.name(), mission.failureReason));
        player.tell(Tr.t("Misiunea #%s a fost marcată ca eșuată. Recompensa nu se plătește.", mission.id));
        return true;
    }

    public boolean complete(PlayerGateway player, String id) {
        var store = store();
        var mission = store.find(id);
        if (mission == null || (!players.isCommissioner(player)
                && (!missionAuthority(player) || !issuerMatches(player, mission)))) {
            player.refuse("straja.mission.no_auth", "straja.remedy.ask_comisar");
            return false;
        }
        if (!"REPORTED".equals(mission.status)) {
            player.refuse("straja.mission.needs_report", "straja.remedy.fix_retry");
            return false;
        }
        if (mission.dueAt <= now()) {
            mission.status = "FAILED";
            mission.failedAt = now();
            mission.failureReason = "deadline_before_completion";
            releaseIssuerBudget(store, mission);
            ctx.missions().write(store);
            notify(mission.target, Tr.t("%sMisiunea #%s a eșuat: termen depășit înainte de închidere.",
                    Text.STRAJA_PREFIX, mission.id));
            player.tell(Tr.t("Misiunea a eșuat: termenul a fost depășit înainte de închidere."));
            return false;
        }
        int claimed = close(player, store, mission);
        player.tell(Tr.t("Misiunea #%s a fost închisă.", mission.id));
        if (mission.reward > 0 && claimed < mission.assignees.size()) {
            player.tell(Tr.t("Recompensa participanților offline rămâne în așteptare până la reconectare."));
        }
        return true;
    }

    /** Completes a mission, credits its participants and pays those online. */
    private int close(PlayerGateway player, MissionStore store, Mission mission) {
        mission.status = "COMPLETED";
        mission.completedAt = now();
        ctx.missions().write(store);
        audit.record(AuditActions.MISSION_COMPLETE, player.name(), player.uuid().toString(),
                mission.target, mission.targetUuid, AuditResults.SUCCESS,
                "completed missionId=" + mission.id + " xp=" + mission.xpReward);
        grantXp(mission);
        // Auto-claim for online participants; offline claims stay pending.
        int claimed = 0;
        for (var entry : mission.assignees) {
            var participant = ctx.server().findPlayer(entry.name);
            if (participant != null && claimReward(participant, mission.id)) claimed++;
        }
        participantNames(mission).forEach(name ->
                notify(name, Tr.t("%sMisiunea #%s a fost închisă de %s.", Text.STRAJA_PREFIX, mission.id,
                        player.name())));
        return claimed;
    }

    // ------------------------------------------------------------ counted goals (#261)

    private MissionObjective.Parsed parse(String objective) {
        return MissionObjective.parse(objective, ctx.world()::knownItem, ctx.world()::knownEntityType);
    }

    private boolean goalValid(PlayerGateway writer, String objective) {
        String error = parse(objective).error();
        if (error != null) writer.refuse(error, "straja.remedy.fix_retry", MissionObjective.MAX_COUNT);
        return error == null;
    }

    private void applyObjective(Mission mission, String objective) {
        var parsed = parse(objective);
        mission.goal = parsed.goal();
        mission.objective = parsed.text().substring(0,
                Math.min(parsed.text().length(), ctx.policies().envelopeMaxBodyLength));
    }

    /** The objective as players read it, without the goal tag. */
    String readable(String objective) {
        return parse(objective).text();
    }

    boolean workingOn(PlayerGateway player, Mission mission) {
        return "ACCEPTED".equals(mission.status) && targetMatches(player, mission) && mission.dueAt > now();
    }

    String progressText(PlayerGateway player, Mission mission) {
        return mission.goal == null ? "-"
                : mission.goalProgress.getOrDefault(playerKey(player), 0) + "/" + mission.goal.count();
    }

    @Override
    public void onKill(PlayerGateway killer, String entityId, String victimName, boolean victimIsPlayer) {
        var store = store();
        var counted = new ArrayList<Mission>();
        for (Mission mission : store.missions) {
            if (mission.goal == null || !workingOn(killer, mission)
                    || !mission.goal.countsKill(entityId, victimName, victimIsPlayer)) continue;
            if (advance(killer, mission, 1)) counted.add(mission);
        }
        if (!counted.isEmpty()) announceProgress(killer, store, counted);
    }

    /** Takes from the chest what the player's fetch missions still need. */
    void collectDeposit(PlayerGateway player, StoragePoint chest) {
        var store = store();
        var counted = new ArrayList<Mission>();
        for (Mission mission : store.missions) {
            if (mission.goal == null || mission.goal.type() != MissionObjective.Type.FETCH_ITEM
                    || !workingOn(player, mission)) continue;
            int taken = ctx.containers().remove(chest.dimension(), chest.x(), chest.y(), chest.z(),
                    mission.goal.target(), missing(player, mission));
            if (taken <= 0) continue;
            advance(player, mission, taken);
            supply.accept(mission.goal.target(), taken);
            counted.add(mission);
        }
        if (!counted.isEmpty()) announceProgress(player, store, counted);
    }

    private int missing(PlayerGateway player, Mission mission) {
        return Math.max(0, mission.goal.count() - mission.goalProgress.getOrDefault(playerKey(player), 0));
    }

    private boolean advance(PlayerGateway player, Mission mission, int units) {
        int step = Math.min(units, missing(player, mission));
        if (step > 0) mission.goalProgress.merge(playerKey(player), step, Integer::sum);
        return step > 0;
    }

    private void announceProgress(PlayerGateway player, MissionStore store, List<Mission> counted) {
        ctx.missions().write(store);
        for (Mission mission : counted) {
            player.actionbarKey("straja.mission.goal_progress", mission.id, progressText(player, mission));
            if (missing(player, mission) > 0) continue;
            if (BOARD_ORIGIN.equals(mission.origin)) {
                // Paying one mission writes the store, so each one starts from a fresh read.
                var fresh = store();
                finishBoardMission(player, fresh, fresh.find(mission.id));
            } else {
                player.tellKey("straja.mission.goal_met", mission.id);
            }
        }
    }

    /** Checks the goal at report time; carried items make up what a fetch mission still lacks. */
    private boolean handIn(PlayerGateway player, MissionStore store, Mission mission) {
        int missing = missing(player, mission);
        if (missing == 0) return true;
        var inventory = player.inventory();
        int carried = 0;
        if (mission.goal.type() == MissionObjective.Type.FETCH_ITEM && inventory != null) {
            for (int slot = 0; slot < inventory.slots(); slot++) {
                if (mission.goal.target().equals(inventory.stackAt(slot).id())) carried += inventory.stackAt(slot).count();
            }
        }
        if (carried < missing) {
            player.refuse("straja.mission.goal_unmet", "straja.remedy.fix_retry", progressText(player, mission),
                    mission.goal.describe());
            return false;
        }
        int left = missing;
        for (int slot = 0; slot < inventory.slots() && left > 0; slot++) {
            var stack = inventory.stackAt(slot);
            if (mission.goal.target().equals(stack.id())) left -= inventory.extract(slot, Math.min(left, stack.count())).count();
        }
        advance(player, mission, missing);
        ctx.missions().write(store);
        supply.accept(mission.goal.target(), missing);
        return true;
    }

    /** The officer approved the reward by posting the order, so a met goal pays at once. */
    private void finishBoardMission(PlayerGateway player, MissionStore store, Mission mission) {
        mission.report = Tr.t("Obiectiv îndeplinit.");
        mission.reportedAt = now();
        close(player, store, mission);
        notify(mission.issuer, Tr.t("%s a terminat misiunea #%s de pe panou.",
                Text.STRAJA_PREFIX + player.name(), mission.id));
    }

    // ------------------------------------------------------------ mission board (#262)

    boolean holdsSealedOrder(PlayerGateway player) {
        if (!hasCarnet(player) || !missionAuthority(player)) return false;
        var draft = draft(player, store());
        return draft != null && draft.packagedAt != null && !draft.signedBy.isEmpty()
                && draft.issuedCount < draft.maxCopies;
    }

    /** Pins every remaining copy of the sealed order to the board. */
    void postDraft(PlayerGateway issuer) {
        var store = store();
        var draft = draft(issuer, store);
        if (!goalValid(issuer, draft.objective) || !scopeValid(issuer, draft.minimumRank, 1)) return;
        int copies = draft.maxCopies - draft.issuedCount;
        if (draft.reward > 0) copies = Math.min(copies, draft.remainingRewardPool / draft.reward);
        if (copies < 1) {
            issuer.refuse("straja.mission.order_funds", "straja.remedy.wait", draft.remainingRewardPool);
            return;
        }
        var budget = reserveIssuerBudget(store, issuer, draft.reward * copies);
        if (!budget.ok()) {
            issuer.refuse("straja.mission.budget_exhausted", "straja.remedy.wait", budget.used(), budget.limit());
            return;
        }
        var posting = new MissionPosting();
        posting.id = store.nextMissionId();
        posting.issuer = issuer.name();
        posting.issuerUuid = issuer.uuid().toString();
        posting.issuerRank = players.state(issuer.uuid()).rank;
        posting.objective = draft.objective;
        posting.minutes = draft.minutes;
        posting.reward = draft.reward;
        posting.xpReward = draft.xpReward;
        posting.minimumRank = draft.minimumRank;
        posting.copiesLeft = copies;
        posting.supersedesPatrol = draft.supersedesPatrol;
        posting.templateId = draft.templateId;
        posting.issuerBudgetKey = budget.key();
        posting.postedAt = now();
        posting.expiresAt = now() + POSTING_DAYS * DAY_MS;
        store.postings.add(posting);
        store.drafts.remove(playerKey(issuer));
        ctx.missions().write(store);
        audit.record(AuditActions.MISSION_POST, issuer.name(), posting.issuerUuid, "", "", AuditResults.SUCCESS,
                "postingId=" + posting.id + " copies=" + copies);
        issuer.tellKey("straja.board.posted", readable(posting.objective), copies, POSTING_DAYS);
    }

    /** Message key of what stops the player from taking the order, or null. */
    String takeProblem(PlayerGateway player, MissionPosting posting) {
        if (posting.copiesLeft < 1 || posting.expiresAt <= now()) return "straja.board.gone";
        if (posting.issuerUuid.equals(playerKey(player))) return "straja.mission.participant_invalid";
        if (posting.takenBy.contains(playerKey(player))) return "straja.board.already_taken";
        var state = players.state(player.uuid());
        return state.rank < posting.minimumRank || state.resignationPending ? "straja.mission.rank_unmet" : null;
    }

    boolean takePosting(PlayerGateway player, String id) {
        if (!guardActive(player, Tr.t("intra într-o misiune"))) return false;
        var store = store();
        var posting = findPosting(store, id);
        String problem = posting == null ? "straja.board.gone" : takeProblem(player, posting);
        if (problem == null && openCountFor(player, store) >= ctx.policies().missionMaxActivePerPlayer) {
            problem = "straja.mission.participant_busy";
        }
        if (problem != null) {
            player.refuse(problem, "straja.remedy.retry");
            return false;
        }
        var mission = new Mission();
        mission.id = store.nextMissionId();
        mission.issuer = posting.issuer;
        mission.issuerUuid = posting.issuerUuid;
        mission.issuerRank = posting.issuerRank;
        mission.target = player.name();
        mission.targetUuid = player.uuid().toString();
        mission.assignees.add(new Mission.Identity(mission.targetUuid, mission.target, now()));
        mission.minimumRank = posting.minimumRank;
        applyObjective(mission, posting.objective);
        mission.minutes = posting.minutes;
        mission.reward = posting.reward;
        mission.xpReward = posting.xpReward;
        mission.rewardStatus = posting.reward > 0 ? "PENDING" : "NONE";
        mission.rewardPayoutId = "mission:" + mission.id + ":reward";
        mission.issuerBudgetKey = posting.issuerBudgetKey;
        mission.issuerBudgetAmount = posting.reward;
        mission.issuerBudgetStatus = posting.reward > 0 ? "RESERVED" : "NONE";
        mission.createdAt = mission.startAt = now();
        mission.acceptedAt = now();
        mission.dueAt = now() + posting.minutes * MINUTE_MS;
        mission.status = "ACCEPTED";
        mission.delivery = "BOARD";
        mission.origin = BOARD_ORIGIN;
        mission.templateId = posting.templateId;
        mission.supersedesPatrol = posting.supersedesPatrol;
        store.missions.add(mission);
        posting.takenBy.add(playerKey(player));
        if (--posting.copiesLeft < 1) store.postings.remove(posting);
        ctx.missions().write(store);
        audit.record(AuditActions.MISSION_ACCEPT, player.name(), mission.targetUuid, mission.issuer,
                mission.issuerUuid, AuditResults.SUCCESS, "board postingId=" + posting.id + " missionId=" + mission.id);
        player.tellKey(mission.goal == null ? "straja.board.taken_manual" : "straja.board.taken",
                mission.id, mission.objective, mission.minutes);
        return true;
    }

    boolean canRemove(PlayerGateway player, MissionPosting posting) {
        return players.isCommissioner(player) || posting.issuerUuid.equals(playerKey(player));
    }

    boolean removePosting(PlayerGateway player, String id) {
        var store = store();
        var posting = findPosting(store, id);
        if (posting == null || !canRemove(player, posting)) {
            player.refuse("straja.board.gone", "straja.remedy.retry");
            return false;
        }
        withdraw(store, posting);
        ctx.missions().write(store);
        player.tellKey("straja.board.withdrawn", readable(posting.objective));
        return true;
    }

    private static MissionPosting findPosting(MissionStore store, String id) {
        return store.postings.stream().filter(posting -> posting.id.equals(id)).findFirst().orElse(null);
    }

    /** Takes the order off the board and frees the budget of its unused copies. */
    private void withdraw(MissionStore store, MissionPosting posting) {
        store.postings.remove(posting);
        store.rewardBudgets.computeIfPresent(posting.issuerBudgetKey,
                (key, used) -> Math.max(0, used - posting.reward * posting.copiesLeft));
    }

    // ------------------------------------------------------------ rewards

    /**
     * XP pays out at completion, not at coin-claim: service blocks are a state
     * credit with no delivery failure mode. Runs once per mission behind the
     * COMPLETED latch, so restart or repeated completion cannot double-grant.
     */
    private void grantXp(Mission mission) {
        if (mission.xpReward <= 0) return;
        for (var entry : mission.assignees) {
            if (entry.uuid == null || entry.uuid.isEmpty()) continue;
            java.util.UUID uuid;
            try {
                uuid = java.util.UUID.fromString(entry.uuid);
            } catch (IllegalArgumentException e) {
                continue;
            }
            try {
                var state = players.state(uuid);
                if (state == null) continue;
                state.serviceBlocks += mission.xpReward;
                players.save(uuid, state);
                notify(entry.name, Tr.t("%s+%s puncte de serviciu pentru misiunea #%s.", Text.STRAJA_PREFIX,
                        mission.xpReward, mission.id));
            } catch (RuntimeException e) {
                // One failed credit never blocks the other participants; the
                // mission stays COMPLETED and the miss is visible in the audit.
                audit.record(AuditActions.MISSION_COMPLETE, mission.issuer, mission.issuerUuid,
                        entry.name, entry.uuid, AuditResults.FAILED,
                        "xp grant failed missionId=" + mission.id);
            }
        }
    }

    private Map<String, Mission.RewardClaim> claims(Mission mission) {
        var participants = mission.assignees;
        int total = Math.max(0, mission.reward);
        int base = participants.isEmpty() ? 0 : total / participants.size();
        int remainder = participants.isEmpty() ? 0 : total % participants.size();
        for (int i = 0; i < participants.size(); i++) {
            var entry = participants.get(i);
            String key = !entry.uuid.isEmpty() ? entry.uuid : PlayerService.canon(entry.name);
            if (key.isEmpty() || mission.rewardClaims.containsKey(key)) continue;
            var claim = new Mission.RewardClaim();
            claim.name = entry.name;
            claim.uuid = entry.uuid;
            claim.amount = base + (i < remainder ? 1 : 0);
            claim.status = claim.amount > 0 ? "PENDING" : "NONE";
            claim.payoutId = participants.size() == 1
                    ? mission.rewardPayoutId
                    : "mission:" + mission.id + ":" + key + ":reward";
            mission.rewardClaims.put(key, claim);
        }
        return mission.rewardClaims;
    }

    private String refreshRewardStatus(Mission mission) {
        var claims = claims(mission);
        var statuses = claims.values().stream().map(c -> c.status).toList();
        if (statuses.isEmpty() || statuses.stream().allMatch("NONE"::equals)) mission.rewardStatus = "NONE";
        else if (statuses.stream().allMatch(s -> "PAID".equals(s) || "NONE".equals(s))) mission.rewardStatus = "PAID";
        else if (statuses.stream().anyMatch("PAYMENT_REVIEW"::equals)) mission.rewardStatus = "PAYMENT_REVIEW";
        else if (statuses.stream().anyMatch("PAID"::equals)) mission.rewardStatus = "PARTIAL";
        else if (statuses.stream().anyMatch("PAYMENT_IN_PROGRESS"::equals)) mission.rewardStatus = "PAYMENT_IN_PROGRESS";
        else if (statuses.stream().anyMatch("PAYMENT_FAILED"::equals)) mission.rewardStatus = "PAYMENT_FAILED";
        else mission.rewardStatus = "PENDING";
        return mission.rewardStatus;
    }

    public boolean claimReward(PlayerGateway player, String id) {
        var store = store();
        var mission = store.find(id);
        if (mission == null || (!targetMatches(player, mission) && !players.isCommissioner(player))) {
            player.refuse("straja.mission.reward_gone", "straja.remedy.retry");
            return false;
        }
        if (!"COMPLETED".equals(mission.status)) {
            player.refuse("straja.mission.reward_early", "straja.remedy.wait");
            return false;
        }
        if (!rewardValid(mission.reward)) {
            player.refuse("straja.mission.reward_invalid_state", "straja.remedy.ask_comisar");
            return false;
        }
        var claims = claims(mission);
        if (mission.reward <= 0) {
            mission.rewardStatus = "NONE";
            ctx.missions().write(store);
            player.refuse("straja.mission.no_reward", "straja.remedy.fix_retry");
            return true;
        }
        PlayerGateway recipient = targetMatches(player, mission) ? player : null;
        if (recipient == null && players.isCommissioner(player)) {
            for (var entry : mission.assignees) {
                // UUID-bound assignees resolve by UUID only; the name lookup is
                // reserved for name-only legacy records.
                var candidate = ctx.server().findPlayer(
                        entry.uuid != null && !entry.uuid.isEmpty() ? entry.uuid : entry.name);
                if (candidate == null) continue;
                var claim = claims.get(playerKey(candidate));
                if (claim != null && Set.of("PENDING", "PAYMENT_FAILED").contains(claim.status)) {
                    recipient = candidate;
                    break;
                }
            }
        }
        if (recipient == null) {
            player.refuse("straja.mission.reward_offline", "straja.remedy.wait");
            return false;
        }
        var claim = claims.get(playerKey(recipient));
        if (claim == null) claim = claims.get(PlayerService.canon(recipient.name())); // name-keyed legacy records
        if (claim == null) {
            player.refuse("straja.mission.no_share", "straja.remedy.retry");
            return false;
        }
        if ("PAID".equals(claim.status) || "NONE".equals(claim.status)) {
            player.refuse("straja.mission.share_paid", "straja.remedy.retry");
            return false;
        }
        if ("PAYMENT_REVIEW".equals(claim.status) || "PAYMENT_IN_PROGRESS".equals(claim.status)) {
            player.refuse("straja.mission.share_pending", "straja.remedy.ask_comisar", mission.id);
            return false;
        }
        claim.status = "PAYMENT_IN_PROGRESS";
        refreshRewardStatus(mission);
        ctx.missions().write(store); // persist before the external coin delivery

        var payout = ctx.currency().deposit(recipient, claim.amount, claim.payoutId);
        if (!payout.ok()) {
            claim.status = payout.delivered() > 0 ? "PAYMENT_REVIEW" : "PAYMENT_FAILED";
            mission.rewardError = String.valueOf(payout.error()).substring(0,
                    Math.min(240, String.valueOf(payout.error()).length()));
            mission.rewardDeliveredDenominations = payout.delivered();
            refreshRewardStatus(mission);
            ctx.missions().write(store);
            audit.record(AuditActions.MISSION_REWARD, player.name(), player.uuid().toString(),
                    recipient.name(), claim.uuid, AuditResults.FAILED, claim.status + " missionId=" + mission.id);
            player.tell(payout.delivered() > 0
                    ? Tr.t("Cota ta a fost livrată parțial; plata este blocată pentru verificarea Comisarului.")
                    : Tr.t("Cota ta nu a putut fi livrată; soldul rămâne în așteptare."));
            return false;
        }
        claim.status = "PAID";
        claim.paidAt = now();
        refreshRewardStatus(mission);
        mission.rewardPaidAt = now();
        ctx.missions().write(store);
        audit.record(AuditActions.MISSION_REWARD, player.name(), player.uuid().toString(),
                recipient.name(), claim.uuid, AuditResults.SUCCESS, "paid" + " missionId=" + mission.id);
        recipient.tell(Tr.t("Ai primit cota ta din recompensa misiunii #%s: %s monede.", mission.id,
                claim.amount));
        if (recipient != player) player.tell(Tr.t("Recompensa a fost livrată lui %s.", recipient.name()));
        return true;
    }

    public boolean recoverReward(PlayerGateway actor, String id) {
        if (!players.isCommissioner(actor)) {
            actor.refuse("straja.mission.recover_comisar", "straja.remedy.ask_comisar");
            return false;
        }
        var store = store();
        var mission = store.find(id);
        if (mission == null || !"COMPLETED".equals(mission.status)) {
            actor.refuse("straja.mission.not_closed", "straja.remedy.retry");
            return false;
        }
        var claims = claims(mission);
        boolean recovered = false;
        for (var entry : mission.assignees) {
            var target = ctx.server().findPlayer(entry.name);
            if (target == null) continue;
            var claim = claims.get(playerKey(target));
            if (claim == null || claim.payoutId.isEmpty()) continue;
            if (!ctx.currency().hasReceipt(target, claim.payoutId)) continue;
            claim.status = "PAID";
            claim.recoveredAt = now();
            recovered = true;
            audit.record(AuditActions.MISSION_REWARD_RECOVER, actor.name(), actor.uuid().toString(),
                    entry.name, entry.uuid, AuditResults.SUCCESS, "receipt_found" + " missionId=" + mission.id);
        }
        refreshRewardStatus(mission);
        mission.rewardRecoveryRequestedAt = now();
        ctx.missions().write(store);
        boolean attempted = recovered;
        for (var entry : mission.assignees) {
            var target = ctx.server().findPlayer(entry.name);
            if (target == null) continue;
            var claim = claims.get(playerKey(target));
            if (claim == null || !Set.of("PENDING", "PAYMENT_FAILED").contains(claim.status)) continue;
            attempted = claimReward(target, id) || attempted;
        }
        if (!attempted) {
            actor.refuse("straja.mission.no_recoverable", "straja.remedy.wait");
        }
        return attempted;
    }

    /**
     * Login recovery: reconciles the player's reward claims on completed
     * missions against payout receipts, then retries pending or interrupted
     * payments while the recipient is online. A claim under PAYMENT_REVIEW is
     * left for the commissioner — a partially delivered payment cannot be
     * resolved automatically.
     */
    @Override
    public void deliverPendingRewards(PlayerGateway player) {
        if (player == null) return;
        String uuid = player.uuid() == null ? "" : player.uuid().toString();
        var store = store();
        List<String> retry = new ArrayList<>();
        boolean changed = false;
        for (Mission mission : store.missions) {
            if (mission == null || !"COMPLETED".equals(mission.status)) continue;
            if (mission.rewardClaims == null) mission.rewardClaims = new java.util.LinkedHashMap<>();
            // claims() materializes the durable per-participant shares on first
            // access — an offline completer may not have an entry yet; persist
            // the materialization so the records survive the next restart.
            int before = mission.rewardClaims.size();
            var claims = claims(mission);
            if (mission.rewardClaims.size() != before) changed = true;
            var claim = claims.get(playerKey(player));
            if (claim == null) {
                claim = claims.get(PlayerService.canon(player.name()));
            }
            if (claim == null || claim.status == null) continue;
            boolean receipt = !claim.payoutId.isEmpty()
                    && ctx.currency().hasReceipt(player, claim.payoutId);
            switch (claim.status) {
                case "PAYMENT_IN_PROGRESS" -> {
                    if (receipt) {
                        claim.status = "PAID";
                        claim.recoveredAt = now();
                        refreshRewardStatus(mission);
                        changed = true;
                        audit.record(AuditActions.MISSION_REWARD_RECOVER, player.name(), uuid,
                                player.name(), uuid, AuditResults.SUCCESS,
                                "receipt_found missionId=" + mission.id);
                    } else {
                        claim.status = "PAYMENT_FAILED";
                        refreshRewardStatus(mission);
                        changed = true;
                        audit.record(AuditActions.MISSION_REWARD_RECOVER, player.name(), uuid,
                                player.name(), uuid, AuditResults.FAILED,
                                "interrupted_payment_retryable missionId=" + mission.id);
                        retry.add(mission.id);
                    }
                }
                case "PENDING", "PAYMENT_FAILED" -> {
                    if (receipt) {
                        claim.status = "PAID";
                        claim.recoveredAt = now();
                        refreshRewardStatus(mission);
                        changed = true;
                        audit.record(AuditActions.MISSION_REWARD_RECOVER, player.name(), uuid,
                                player.name(), uuid, AuditResults.SUCCESS,
                                "receipt_found missionId=" + mission.id);
                    } else {
                        retry.add(mission.id);
                    }
                }
                default -> {}
            }
        }
        if (changed) ctx.missions().write(store);
        for (String id : retry) claimReward(player, id);
    }

    // ------------------------------------------------------------ lifecycle

    private void expire(MissionStore store, Mission mission) {
        if (mission == null || !mission.isOpen()) return;
        mission.status = "EXPIRED";
        mission.expiredAt = now();
        releaseIssuerBudget(store, mission);
        audit.record(AuditActions.MISSION_EXPIRE, "", "", "", "", AuditResults.SUCCESS,
                "deadline missionId=" + mission.id);
        notify(mission.target, Tr.t("%sMisiunea #%s a expirat.", Text.STRAJA_PREFIX, mission.id));
        notify(mission.issuer, Tr.t("%sMisiunea #%s a expirat pentru %s.", Text.STRAJA_PREFIX, mission.id,
                mission.target));
    }

    /** Tick: open missions past their deadline fail (accepted) or expire (issued). */
    @Override
    public void tick() {
        var store = store();
        boolean changed = false;
        for (Mission mission : store.missions) {
            if (!mission.isOpen() || mission.dueAt > now()) continue;
            boolean wasAccepted = "ACCEPTED".equals(mission.status) || "REPORTED".equals(mission.status);
            mission.status = wasAccepted ? AuditResults.FAILED : "EXPIRED";
            if (wasAccepted) {
                mission.failedAt = now();
                mission.failureReason = "deadline";
            } else {
                mission.expiredAt = now();
            }
            releaseIssuerBudget(store, mission);
            changed = true;
            String resultText = wasAccepted ? Tr.t("a eșuat: termen depășit") : Tr.t("a expirat");
            notify(mission.target, Text.STRAJA_PREFIX + Tr.t("Misiunea #%s %s.", mission.id, resultText));
            notify(mission.issuer, Text.STRAJA_PREFIX
                    + Tr.t("Misiunea #%s %s pentru %s.", mission.id, resultText, mission.target));
        }
        for (MissionPosting posting : List.copyOf(store.postings)) {
            if (posting.expiresAt > now()) continue;
            withdraw(store, posting);
            changed = true;
        }
        changed |= pruneClosedMissions(store);
        if (changed) ctx.missions().write(store);
    }

    /**
     * Bounds the mission store to {@code missionRetentionLimit} closed missions.
     * Open missions are never pruned; closed missions with unsettled reward
     * work (pending payment or recovery) are kept until they resolve.
     */
    private boolean pruneClosedMissions(MissionStore store) {
        int limit = ctx.policies().missionRetentionLimit;
        if (limit <= 0) return false;
        List<Mission> prunable = new ArrayList<>();
        int kept = 0;
        for (Mission mission : store.missions) {
            if (mission.isOpen() || hasUnsettledReward(mission)) {
                kept++;
                continue;
            }
            prunable.add(mission);
        }
        if (kept + prunable.size() <= limit) return false;
        prunable.sort(Comparator.comparingLong(MissionService::closedAt).reversed());
        int surplus = Math.max(0, kept + prunable.size() - limit);
        List<Mission> doomed = prunable.subList(Math.max(0, prunable.size() - surplus), prunable.size());
        boolean removed = store.missions.removeAll(doomed);
        if (removed) {
            audit.record(AuditActions.MISSION_PRUNED, "system", "", "", "", AuditResults.SUCCESS,
                    "removed=" + doomed.size() + " limit=" + limit);
        }
        return removed;
    }

    private static boolean hasUnsettledReward(Mission mission) {
        if (!Set.of("NONE", "PAID").contains(mission.rewardStatus)) return true;
        for (Mission.RewardClaim claim : mission.rewardClaims.values()) {
            if (!"PAID".equals(claim.status) && !"NONE".equals(claim.status)) return true;
        }
        return false;
    }

    private static long closedAt(Mission mission) {
        long at = mission.createdAt;
        if (mission.completedAt != null) at = Math.max(at, mission.completedAt);
        if (mission.failedAt != null) at = Math.max(at, mission.failedAt);
        if (mission.expiredAt != null) at = Math.max(at, mission.expiredAt);
        if (mission.cancelledAt != null) at = Math.max(at, mission.cancelledAt);
        return at;
    }

    /** Cancels open missions when a player's role/status changes (suspend/fire/etc.). */
    public int cancelOpenFor(PlayerGateway player, String reason) {
        var store = store();
        int changed = 0;
        String cancellationReason = reason == null || reason.isBlank() ? Tr.t("schimbare de statut") : reason;
        for (Mission mission : store.missions) {
            if (!mission.isOpen()) continue;
            if (!targetMatches(player, mission) && !issuerMatches(player, mission)) continue;
            mission.status = "CANCELLED_ROLE_CHANGE";
            mission.cancelledAt = now();
            mission.cancellationReason = cancellationReason;
            releaseIssuerBudget(store, mission);
            changed++;
            String other = targetMatches(player, mission) ? mission.issuer : mission.target;
            notify(other, Tr.t("%sMisiunea #%s a fost anulată: %s.", Text.STRAJA_PREFIX, mission.id,
                    mission.cancellationReason));
        }
        if (changed > 0) {
            ctx.missions().write(store);
            audit.record(AuditActions.MISSION_CANCEL_ROLE_CHANGE, player.name(), player.uuid().toString(),
                    "", "", AuditResults.SUCCESS, cancellationReason + " count=" + changed);
        }
        return changed;
    }

    // ------------------------------------------------------------ helpers

    private boolean guardActive(PlayerGateway player, String action) {
        var state = players.state(player.uuid());
        if (!players.permissionLevel(player, state).atLeast(PermissionLevel.GUARD)) {
            player.refuse("straja.mission.action_rank", "straja.remedy.duty", action);
            return false;
        }
        return true;
    }

    private void notify(String name, String text) {
        if (name == null || name.isEmpty()) return;
        var target = ctx.server().findPlayer(name);
        if (target != null) target.tell(text);
    }

    private List<String> participantNames(Mission mission) {
        List<String> names = new ArrayList<>();
        for (var entry : mission.assignees) if (entry.name != null) names.add(entry.name);
        return names;
    }

    public String summary(Mission mission) {
        var participants = participantNames(mission);
        String participantLabel = participants.size() > 1 ? String.join(", ", participants)
                : (mission.target.isEmpty() ? (participants.isEmpty() ? "—" : participants.get(0)) : mission.target);
        String base = Tr.t("#%s [%s] pentru %s — %s min — reward %s +%s pct%s — minim %s — %s/%s "
                + "participanți — începe %s — %s", mission.id, mission.status, participantLabel,
                mission.minutes, mission.reward, mission.xpReward,
                (mission.openRecruitment ? Tr.t(" — deschis") : ""),
                ctx.policies().rankName(mission.minimumRank), participants.size(), mission.maxAssignees,
                Tr.t(mission.startLabel), mission.objective);
        if (mission.goal != null) {
            List<String> progress = new ArrayList<>();
            for (var entry : mission.assignees) {
                progress.add(entry.name + " " + mission.goalProgress.getOrDefault(
                        entry.uuid.isEmpty() ? PlayerService.canon(entry.name) : entry.uuid, 0)
                        + "/" + mission.goal.count());
            }
            base += Tr.t(" — progres: %s", String.join(", ", progress));
        }
        if ("REPORTED".equals(mission.status) && mission.report != null && !mission.report.isEmpty()) {
            base += Tr.t(" — raport: %s", mission.report.substring(0, Math.min(mission.report.length(), 160)));
        }
        return base;
    }

    private String pretty(long timestamp) {
        return java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
                .format(java.time.Instant.ofEpochMilli(timestamp).atZone(java.time.ZoneId.systemDefault()));
    }
}
