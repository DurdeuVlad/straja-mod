package com.dwurdy.straja.application.service;

import com.dwurdy.straja.application.StrajaContext;
import com.dwurdy.straja.application.port.in.ComplaintRoleplayUseCase;
import com.dwurdy.straja.application.port.out.PlayerGateway;
import com.dwurdy.straja.domain.model.Capability;
import com.dwurdy.straja.domain.model.Complaint;
import com.dwurdy.straja.domain.model.ComplaintStore;
import com.dwurdy.straja.domain.model.SetupData;
import com.dwurdy.straja.domain.model.StrajaPolicies;
import com.dwurdy.straja.domain.model.GuardState;

import com.dwurdy.straja.domain.model.Tr;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import com.dwurdy.straja.domain.model.AuditActions;
import com.dwurdy.straja.domain.model.AuditResults;

/** Citizen complaints: submission, investigation, report, review and rewards. */
public class ComplaintService implements ComplaintRoleplayUseCase {
    private static final long DAY_MS = 24L * 60 * 60 * 1000;
    private static final int FIELD_LIMIT = 80;
    private static final int FORM_PROTOCOL_LIMIT = 2000;
    private static final int WITHDRAW_REASON_LIMIT = 240;

    private final StrajaContext ctx;
    private final PlayerService players;
    private final AuditService audit;
    private ComplaintEscalationService v2Escalation;

    public ComplaintService(StrajaContext ctx, PlayerService players, AuditService audit) {
        this.ctx = ctx;
        this.players = players;
        this.audit = audit;
    }

    public void useV2Escalation(ComplaintEscalationService escalation) {
        this.v2Escalation = escalation;
    }

    private StrajaPolicies p() {
        return ctx.policies();
    }

    private long now() {
        return ctx.clock().nowMillis();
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

    private boolean atLocation(PlayerGateway player, String... keys) {
        for (String key : keys) if (near(player, location(key), 6)) return true;
        return false;
    }

    private boolean canInvestigate(PlayerGateway player) {
        return players.hasCapability(player, Capability.INVESTIGATE_COMPLAINTS);
    }

    private boolean canReview(PlayerGateway player) {
        return players.isCommissioner(player) || players.hasCapability(player, Capability.APPROVE_REWARDS);
    }

    private static boolean blank(String value) {
        return value == null || value.isEmpty();
    }

    private record AccusedIdentity(String name, String uuid) {}

    /**
     * Resolve an accused player by live identity first, then by persisted
     * identity history. A historical display name is only accepted when it
     * maps to exactly one persisted UUID; arbitrary offline names are never
     * treated as identities.
     */
    private AccusedIdentity resolveAccused(String input) {
        PlayerGateway live = ctx.server().findPlayer(input);
        if (live != null && live.isOnline()) {
            String uuid = live.uuid() == null ? "" : live.uuid().toString();
            return new AccusedIdentity(live.name(), uuid);
        }

        UUID requestedUuid = null;
        try {
            requestedUuid = UUID.fromString(input);
        } catch (IllegalArgumentException ignored) {
            // The input may be a previously persisted display name.
        }

        UUID match = requestedUuid;
        String matchName = null;
        if (match != null && !ctx.players().knownIds().contains(match)) return null;
        if (match == null) {
            for (UUID knownId : ctx.players().knownIds()) {
                GuardState state = ctx.players().read(knownId);
                if (state.lastKnownName != null && state.lastKnownName.equalsIgnoreCase(input)) {
                    if (match != null) return null; // ambiguous historical name
                    match = knownId;
                    matchName = state.lastKnownName;
                }
            }
        }
        if (match == null) return null;
        if (matchName == null) {
            GuardState state = ctx.players().read(match);
            matchName = blank(state.lastKnownName) ? match.toString() : state.lastKnownName;
        }
        return new AccusedIdentity(matchName, match.toString());
    }

    private static Complaint.Participant participantOf(Complaint complaint, PlayerGateway player) {
        if (complaint.participants == null) return null;
        for (Complaint.Participant participant : complaint.participants) {
            if (participant != null
                    && PlayerService.identityMatches(player, participant.uuid, participant.name)) {
                return participant;
            }
        }
        return null;
    }

    /** Read-only projection of the complaint actions currently available to the player. */
    @Override
    public List<AvailableAction> availableActions(PlayerGateway player) {
        ComplaintStore data = ctx.complaints().read();
        List<AvailableAction> actions = new ArrayList<>();
        boolean atReception = atLocation(player, "receptionist");
        boolean atSecretary = atLocation(player, "secretary");
        boolean investigate = canInvestigate(player);
        boolean review = canReview(player);
        long active = data.complaints.stream().filter(c -> c != null && c.isOpen()
                && PlayerService.identityMatches(player, c.complainantUuid, c.complainant)).count();
        if (p().complaintsEnabled && atReception && active < p().complaintMaxActivePerComplainant) {
            actions.add(new AvailableAction(Action.SUBMIT, ""));
        }
        if ((investigate || review) && atSecretary) {
            actions.add(new AvailableAction(Action.LIST, ""));
        }
        for (Complaint complaint : data.complaints) {
            if (complaint == null || !complaint.isOpen()) continue;
            String id = complaint.id == null ? "" : complaint.id;
            if (investigate && atSecretary && ("SUBMITTED".equals(complaint.status)
                    || ("CLAIMED".equals(complaint.status) && (blank(complaint.leadUuid)
                            || PlayerService.identityMatches(player, complaint.leadUuid, complaint.lead))))) {
                actions.add(new AvailableAction(Action.CLAIM, id));
            }
            Complaint.Participant participant = participantOf(complaint, player);
            if (participant != null && "INVITED".equals(participant.status)
                    && (atSecretary || atReception)) {
                actions.add(new AvailableAction(Action.JOIN, id));
            }
            if (participant != null && "JOINED".equals(participant.status) && atSecretary) {
                actions.add(new AvailableAction(Action.LEAVE, id));
            }
            if (investigate && atSecretary
                    && List.of("CLAIMED", "INVESTIGATING").contains(complaint.status)
                    && PlayerService.identityMatches(player, complaint.leadUuid, complaint.lead)) {
                actions.add(new AvailableAction(Action.REPORT, id));
            }
            boolean actionable = List.of("REPORT_SUBMITTED", "UNDER_REVIEW").contains(complaint.status);
            boolean own = PlayerService.identityMatches(player, complaint.complainantUuid, complaint.complainant);
            if (actionable && atReception && own) {
                actions.add(new AvailableAction(Action.CONFIRM, id));
                actions.add(new AvailableAction(Action.WITHDRAW, id));
            }
            if (actionable && review && atSecretary && !own) {
                actions.add(new AvailableAction(Action.REVIEW, id));
            }
        }
        return List.copyOf(actions);
    }

    @Override
    public Limits limits() {
        return new Limits(
                Math.min(p().complaintMaxDescriptionLength, FORM_PROTOCOL_LIMIT),
                Math.min(p().complaintMaxEvidenceLength, FORM_PROTOCOL_LIMIT),
                WITHDRAW_REASON_LIMIT);
    }

    /**
     * Reward keys: UUID when the record is UUID-bound, otherwise a namespaced
     * legacy name key ("name:<canon>") for name-only migrated records. A UUID
     * key can never be claimed by a name-spoofed player.
     */
    private List<String> participantKeys(Complaint complaint) {
        List<String> keys = new ArrayList<>();
        addKey(keys, complaint.leadUuid, complaint.lead);
        for (Complaint.Participant participant : complaint.participants) {
            if ("JOINED".equals(participant.status)) addKey(keys, participant.uuid, participant.name);
        }
        return keys;
    }

    private static void addKey(List<String> keys, String uuid, String name) {
        String key = uuid != null && !uuid.isEmpty() ? uuid
                : (name != null && !name.isEmpty() ? "name:" + PlayerService.canon(name) : "");
        if (!key.isEmpty() && !keys.contains(key)) keys.add(key);
    }

    /** The key under which this player may claim a share, or null. */
    private static String matchingKey(PlayerGateway player, List<String> keys) {
        String uuid = player.uuid() == null ? "" : player.uuid().toString();
        if (!uuid.isEmpty() && keys.contains(uuid)) return uuid;
        String nameKey = "name:" + PlayerService.canon(player.name());
        return keys.contains(nameKey) ? nameKey : null;
    }

    private int rewardSuggestion(Complaint complaint) {
        Integer configured = p().complaintRewardBySeverity.get(complaint.severity);
        return configured != null ? configured : p().complaintRewardBySeverity.getOrDefault(1, 25);
    }

    // ---------------------------------------------------------------- submit

    public boolean submit(PlayerGateway player, String accused, String category, String description) {
        if (!p().complaintsEnabled) {
            player.refuse("straja.complaint.disabled", "straja.remedy.ask_comisar");
            return false;
        }
        if (!atLocation(player, "receptionist")) {
            player.refuse("straja.complaint.at_reception", "straja.remedy.reception");
            return false;
        }
        String accusedName = accused == null ? "" : accused.trim();
        String categoryName = category == null ? "" : category.trim();
        String text = description == null ? "" : description.trim();
        if (accusedName.isEmpty() || accusedName.length() > FIELD_LIMIT
                || categoryName.isEmpty() || categoryName.length() > FIELD_LIMIT
                || text.isEmpty() || text.length() > p().complaintMaxDescriptionLength) {
            player.refuse("straja.complaint.form_incomplete", "straja.remedy.fix_retry", FIELD_LIMIT, p().complaintMaxDescriptionLength);
            return false;
        }
        AccusedIdentity target = resolveAccused(accusedName);
        if (target == null) {
            player.refuse("straja.complaint.accused_unknown", "straja.remedy.fix_retry");
            return false;
        }
        if (PlayerService.identityMatches(player,
                target.uuid(), target.name())) {
            player.refuse("straja.complaint.self", "straja.remedy.fix_retry");
            return false;
        }
        ComplaintStore data = ctx.complaints().read();
        String key = player.uuid().toString();
        long active = data.complaints.stream().filter(c -> c != null && c.isOpen()
                && PlayerService.identityMatches(player, c.complainantUuid, c.complainant)).count();
        if (active >= p().complaintMaxActivePerComplainant) {
            player.refuse("straja.complaint.too_many", "straja.remedy.wait");
            return false;
        }
        Complaint complaint = new Complaint();
        complaint.id = data.nextComplaintId();
        complaint.complainant = player.name();
        complaint.complainantUuid = key;
        complaint.accused = target.name();
        complaint.accusedUuid = target.uuid();
        complaint.category = categoryName;
        complaint.description = text;
        complaint.severity = Math.max(1, p().complaintDefaultSeverity);
        complaint.status = "SUBMITTED";
        complaint.createdAt = now();
        data.complaints.add(complaint);
        ctx.complaints().write(data);
        if (v2Escalation != null) {
            v2Escalation.assignDeadline(complaint.id, p().complaintSlaMillis);
            v2Escalation.linkInvestigationMission(complaint.id);
        }
        audit.record(AuditActions.COMPLAINT_SUBMIT, player.name(), key, complaint.accused, complaint.accusedUuid, AuditResults.SUCCESS, "submitted complaintId=" + complaint.id + " category=" + complaint.category);
        player.tell(Tr.t("Plângerea %s a fost înregistrată. Vei putea confirma rezultatul la recepționistă.",
                complaint.id));
        return true;
    }

    public void list(PlayerGateway player) {
        if (!canInvestigate(player) && !canReview(player)) {
            player.refuse("straja.complaint.view_rank", "straja.remedy.instructor");
            return;
        }
        ComplaintStore data = ctx.complaints().read();
        int shown = 0;
        for (int i = data.complaints.size() - 1; i >= 0 && shown < 30; i--) {
            Complaint c = data.complaints.get(i);
            if (!c.isOpen()) continue;
            player.tell(c.id + " [" + c.status + "] " + c.category + " | " + c.complainant + " → " + c.accused
                    + (c.lead.isEmpty() ? "" : " | lead: " + c.lead));
            shown++;
        }
    }

    // ---------------------------------------------------------------- claim/mobilize

    public boolean claim(PlayerGateway player, String id) {
        if (!canInvestigate(player)) {
            player.refuse("straja.complaint.claim_rank", "straja.remedy.instructor");
            return false;
        }
        ComplaintStore data = ctx.complaints().read();
        Complaint complaint = data.find(id);
        if (complaint == null || !List.of("SUBMITTED", "CLAIMED").contains(complaint.status)) {
            player.refuse("straja.complaint.claim_gone", "straja.remedy.retry");
            return false;
        }
        if (!complaint.leadUuid.isEmpty() && !complaint.leadUuid.equals(player.uuid().toString())) {
            player.refuse("straja.complaint.already_claimed", "straja.remedy.fix_retry", complaint.lead);
            return false;
        }
        if (!atLocation(player, "secretary")) {
            player.refuse("straja.complaint.claim_secretary", "straja.remedy.secretary");
            return false;
        }
        complaint.lead = player.name();
        complaint.leadUuid = player.uuid().toString();
        complaint.status = "CLAIMED";
        complaint.claimedAt = now();
        ctx.complaints().write(data);
        audit.record(AuditActions.COMPLAINT_CLAIM, player.name(), player.uuid().toString(), complaint.complainant, complaint.complainantUuid, AuditResults.SUCCESS, "case_lead complaintId=" + complaint.id);
        player.tell(Tr.t("Ai preluat dosarul %s.", complaint.id));
        return true;
    }

    public boolean mobilize(PlayerGateway player, String id, PlayerGateway target) {
        if (!players.hasCapability(player, Capability.MOBILIZE_PLAYERS)) {
            player.refuse("straja.complaint.mobilize_rank", "straja.remedy.instructor");
            return false;
        }
        ComplaintStore data = ctx.complaints().read();
        Complaint complaint = data.find(id);
        if (complaint == null || !PlayerService.identityMatches(player, complaint.leadUuid, complaint.lead)
                || !complaint.isOpen()) {
            player.refuse("straja.complaint.not_assigned", "straja.remedy.retry");
            return false;
        }
        if (target == null || !players.hasCapability(target, Capability.ASSIST_COMPLAINTS)) {
            player.refuse("straja.complaint.participant_inactive", "straja.remedy.duty");
            return false;
        }
        if (!players.isCommissioner(player) && players.state(target).rank >= players.state(player).rank) {
            player.refuse("straja.complaint.mobilize_ranks", "straja.remedy.fix_retry");
            return false;
        }
        for (Complaint.Participant participant : complaint.participants) {
            if (PlayerService.identityMatches(target, participant.uuid, participant.name)
                    && !"LEFT".equals(participant.status)) {
                player.refuse("straja.complaint.already_on_case", "straja.remedy.fix_retry");
                return false;
            }
        }
        long joined = complaint.participants.stream().filter(item -> !"LEFT".equals(item.status)).count();
        if (joined >= p().complaintMaxParticipants) {
            player.refuse("straja.complaint.case_full", "straja.remedy.wait");
            return false;
        }
        Complaint.Participant participant = new Complaint.Participant();
        participant.uuid = target.uuid().toString();
        participant.name = target.name();
        participant.rank = players.state(target).rank;
        participant.status = "INVITED";
        participant.invitedAt = now();
        complaint.participants.add(participant);
        ctx.complaints().write(data);
        target.tell(Tr.t("%s %s te-a mobilizat pentru dosarul %s. Prezintă-te la secretară pentru "
                + "confirmarea participării la acest dosar.",
                ctx.policies().rankName(players.state(player).rank), player.name(), complaint.id));
        audit.record(AuditActions.COMPLAINT_MOBILIZE, player.name(), player.uuid().toString(), target.name(), target.uuid().toString(), AuditResults.SUCCESS, "invited complaintId=" + complaint.id);
        player.tell(Tr.t("%s a fost mobilizat pe dosarul %s.", target.name(), complaint.id));
        return true;
    }

    public boolean join(PlayerGateway player, String id) {
        if (!players.hasCapability(player, Capability.ASSIST_COMPLAINTS)) {
            player.refuse("straja.complaint.join_inactive", "straja.remedy.duty");
            return false;
        }
        if (!atLocation(player, "secretary", "receptionist")) {
            player.refuse("straja.complaint.checkin_secretary", "straja.remedy.secretary");
            return false;
        }
        ComplaintStore data = ctx.complaints().read();
        Complaint complaint = data.find(id);
        Complaint.Participant participant = null;
        if (complaint != null) {
            for (Complaint.Participant p : complaint.participants) {
                if (PlayerService.identityMatches(player, p.uuid, p.name) && "INVITED".equals(p.status)) participant = p;
            }
        }
        if (participant == null) {
            player.refuse("straja.complaint.no_mobilization", "straja.remedy.retry");
            return false;
        }
        participant.status = "JOINED";
        participant.joinedAt = now();
        if ("CLAIMED".equals(complaint.status)) complaint.status = "INVESTIGATING";
        ctx.complaints().write(data);
        audit.record(AuditActions.COMPLAINT_JOIN, player.name(), player.uuid().toString(), complaint.complainant, complaint.complainantUuid, AuditResults.SUCCESS, "reported_at_secretary complaintId=" + complaint.id);
        player.tell(Tr.t("Te-ai raportat pentru dosarul %s.", complaint.id));
        return true;
    }

    public boolean leave(PlayerGateway player, String id) {
        ComplaintStore data = ctx.complaints().read();
        Complaint complaint = data.find(id);
        Complaint.Participant participant = null;
        if (complaint != null) {
            for (Complaint.Participant p : complaint.participants) {
                if (PlayerService.identityMatches(player, p.uuid, p.name) && "JOINED".equals(p.status)) participant = p;
            }
        }
        if (participant == null) {
            player.refuse("straja.complaint.not_participant", "straja.remedy.retry");
            return false;
        }
        if (!atLocation(player, "secretary")) {
            player.refuse("straja.complaint.leave_secretary", "straja.remedy.secretary");
            return false;
        }
        participant.status = "LEFT";
        participant.leftAt = now();
        ctx.complaints().write(data);
        audit.record(AuditActions.COMPLAINT_LEAVE, player.name(), player.uuid().toString(), complaint.complainant, complaint.complainantUuid, AuditResults.SUCCESS, "left_case complaintId=" + complaint.id);
        player.tell(Tr.t("Ai ieșit din dosarul %s. Retragerea rămâne în istoricul cazului.", complaint.id));
        return true;
    }

    // ---------------------------------------------------------------- report/review

    public boolean report(PlayerGateway player, String id, String report) {
        if (!canInvestigate(player)) {
            player.refuse("straja.complaint.report_rank", "straja.remedy.instructor");
            return false;
        }
        String text = report == null ? "" : report.trim();
        if (text.isEmpty() || text.length() > p().complaintMaxEvidenceLength) {
            player.refuse("straja.complaint.report_required", "straja.remedy.fix_retry", p().complaintMaxEvidenceLength);
            return false;
        }
        ComplaintStore data = ctx.complaints().read();
        Complaint complaint = data.find(id);
        if (complaint == null || !PlayerService.identityMatches(player, complaint.leadUuid, complaint.lead)
                || !List.of("CLAIMED", "INVESTIGATING").contains(complaint.status)) {
            player.refuse("straja.complaint.report_closed", "straja.remedy.retry");
            return false;
        }
        if (!atLocation(player, "secretary")) {
            player.refuse("straja.complaint.report_secretary", "straja.remedy.secretary");
            return false;
        }
        complaint.report = text;
        complaint.reportAt = now();
        complaint.status = "REPORT_SUBMITTED";
        ctx.complaints().write(data);
        PlayerGateway complainant = ctx.server().findPlayer(complaint.complainant);
        if (complainant != null) complainant.refuse("straja.complaint.confirm_reception", "straja.remedy.reception", complaint.id);
        audit.record(AuditActions.COMPLAINT_REPORT, player.name(), player.uuid().toString(), complaint.complainant, complaint.complainantUuid, AuditResults.SUCCESS, "report_submitted complaintId=" + complaint.id);
        player.tell(Tr.t("Raportul dosarului %s a fost trimis spre verificare.", complaint.id));
        return true;
    }

    public boolean complainantDecision(PlayerGateway player, String id, String decision, String reason) {
        if (!atLocation(player, "receptionist")) {
            player.refuse("straja.complaint.confirmation_reception", "straja.remedy.reception");
            return false;
        }
        ComplaintStore data = ctx.complaints().read();
        Complaint complaint = data.find(id);
        if (complaint == null
                || !PlayerService.identityMatches(player, complaint.complainantUuid, complaint.complainant)) {
            player.refuse("straja.complaint.not_yours", "straja.remedy.retry");
            return false;
        }
        if (!List.of("REPORT_SUBMITTED", "UNDER_REVIEW").contains(complaint.status)) {
            player.refuse("straja.complaint.no_report", "straja.remedy.instructor");
            return false;
        }
        if (com.dwurdy.straja.domain.model.DecisionWords.is(decision,
                com.dwurdy.straja.domain.model.DecisionWords.COMPLAINT_WITHDRAW)) {
            String trimmed = reason == null ? "" : reason.trim();
            if (trimmed.isEmpty() || trimmed.length() > WITHDRAW_REASON_LIMIT) {
                player.refuse("straja.complaint.withdraw_reason", "straja.remedy.fix_retry", WITHDRAW_REASON_LIMIT);
                return false;
            }
            complaint.status = "WITHDRAWN";
            complaint.complainantDecision = "WITHDRAWN";
            complaint.withdrawnAt = now();
            complaint.withdrawReason = trimmed;
            ctx.complaints().write(data);
            audit.record(AuditActions.COMPLAINT_WITHDRAW, player.name(), player.uuid().toString(), player.name(), player.uuid().toString(), AuditResults.SUCCESS, "complainant_withdrew complaintId=" + complaint.id);
            player.tell(Tr.t("Plângerea %s a fost retrasă și trimisă în istoricul secției.", complaint.id));
            return true;
        }
        if (!com.dwurdy.straja.domain.model.DecisionWords.is(decision,
                com.dwurdy.straja.domain.model.DecisionWords.COMPLAINT_SATISFY)) {
            player.refuse("straja.complaint.decision_reception", "straja.remedy.reception");
            return false;
        }
        complaint.status = "UNDER_REVIEW";
        complaint.complainantDecision = "SATISFIED";
        complaint.satisfiedAt = now();
        ctx.complaints().write(data);
        audit.record(AuditActions.COMPLAINT_SATISFIED, player.name(), player.uuid().toString(), player.name(), player.uuid().toString(), AuditResults.SUCCESS, "complainant_confirmed complaintId=" + complaint.id);
        player.tell(Tr.t("Ai confirmat că dosarul %s a fost soluționat.", complaint.id));
        return true;
    }

    @Override
    public boolean confirm(PlayerGateway player, String id) {
        return complainantDecision(player, id, "confirm", null);
    }

    @Override
    public boolean withdraw(PlayerGateway player, String id, String reason) {
        return complainantDecision(player, id, "withdraw", reason);
    }

    // ---------------------------------------------------------------- rewards

    private boolean reserveBudget(PlayerGateway player, int amount, ComplaintStore data) {
        if (players.isCommissioner(player)) return true;
        int limit = Math.max(0, p().complaintMaxRewardPerReviewerPerDay);
        long window = now() / DAY_MS;
        String key = window + ":" + player.uuid();
        int used = data.rewardBudgets.getOrDefault(key, 0);
        if (amount < 0 || used + amount > limit) {
            player.refuse("straja.complaint.budget", "straja.remedy.wait", used, limit);
            return false;
        }
        data.rewardBudgets.put(key, used + amount);
        return true;
    }

    private int deliverReward(ComplaintStore data, Complaint complaint) {
        int total = Math.max(0, complaint.rewardTotal);
        if (total == 0) {
            complaint.rewardStatus = "PAID";
            return 0;
        }
        List<String> keys = participantKeys(complaint);
        if (complaint.rewardShares.isEmpty()) {
            int base = keys.isEmpty() ? 0 : total / keys.size();
            int remainder = total - base * keys.size();
            for (String key : keys) {
                complaint.rewardShares.put(key, base + (remainder > 0 ? 1 : 0));
                if (remainder > 0) remainder--;
            }
        }
        for (String key : keys) {
            if (!"PAID".equals(complaint.rewardClaims.get(key))) complaint.rewardClaims.put(key, "PENDING");
        }
        int delivered = 0;
        for (PlayerGateway recipient : ctx.server().onlinePlayers()) {
            String key = matchingKey(recipient, keys);
            if (key == null || "PAID".equals(complaint.rewardClaims.get(key))) continue;
            int amount = complaint.rewardShares.getOrDefault(key, 0);
            var payout = ctx.currency().deposit(recipient, amount, "complaint:" + complaint.id + ":" + key);
            if (payout.ok()) {
                complaint.rewardClaims.put(key, "PAID");
                delivered += amount;
                recipient.tell(Tr.t("Ai primit %s monede pentru investigația %s.", amount, complaint.id));
            }
        }
        complaint.rewardStatus = keys.stream().allMatch(k -> "PAID".equals(complaint.rewardClaims.get(k))) ? "PAID" : "PENDING";
        return delivered;
    }

    /** Re-delivers pending rewards to a player that just came online. */
    @Override
    public void claimPendingRewards(PlayerGateway player) {
        ComplaintStore data = ctx.complaints().read();
        boolean changed = false;
        for (Complaint complaint : data.complaints) {
            if (!"CLOSED".equals(complaint.status) || !"PENDING".equals(complaint.rewardStatus)) continue;
            String key = matchingKey(player, participantKeys(complaint));
            if (key == null || "PAID".equals(complaint.rewardClaims.get(key))) continue;
            int before = complaint.rewardClaims.size();
            deliverReward(data, complaint);
            changed = changed || complaint.rewardClaims.size() != before || "PAID".equals(complaint.rewardStatus);
        }
        if (changed) ctx.complaints().write(data);
    }

    public boolean review(PlayerGateway player, String id, String decision, Integer reward) {
        if (!canReview(player)) {
            player.refuse("straja.complaint.verify_rank", "straja.remedy.ask_comisar");
            return false;
        }
        ComplaintStore data = ctx.complaints().read();
        Complaint complaint = data.find(id);
        if (complaint == null || !List.of("REPORT_SUBMITTED", "UNDER_REVIEW").contains(complaint.status)) {
            player.refuse("straja.complaint.not_ready", "straja.remedy.retry");
            return false;
        }
        if (PlayerService.identityMatches(player, complaint.complainantUuid, complaint.complainant)) {
            player.refuse("straja.complaint.self_verify", "straja.remedy.fix_retry");
            return false;
        }
        if (!atLocation(player, "secretary")) {
            player.refuse("straja.complaint.verify_secretary", "straja.remedy.secretary");
            return false;
        }
        if (com.dwurdy.straja.domain.model.DecisionWords.is(decision,
                com.dwurdy.straja.domain.model.DecisionWords.COMPLAINT_RETURN)) {
            complaint.status = "INVESTIGATING";
            complaint.reviewedBy = player.name();
            complaint.reviewNote = Tr.t("Raport returnat pentru completări.");
            ctx.complaints().write(data);
            player.tell(Tr.t("Dosarul a fost returnat pentru completări."));
            return true;
        }
        if (com.dwurdy.straja.domain.model.DecisionWords.is(decision,
                com.dwurdy.straja.domain.model.DecisionWords.COMPLAINT_DISMISS)) {
            complaint.status = "CLOSED";
            complaint.resolution = "UNFOUNDED";
            complaint.rewardTotal = 0;
            complaint.rewardStatus = "NONE";
            complaint.reviewedBy = player.name();
            complaint.closedAt = now();
            ctx.complaints().write(data);
            audit.record(AuditActions.COMPLAINT_CLOSE, player.name(), player.uuid().toString(), complaint.complainant, complaint.complainantUuid, AuditResults.SUCCESS, "unfounded complaintId=" + complaint.id);
            player.tell(Tr.t("Dosarul %s a fost închis ca nefondat.", complaint.id));
            return true;
        }
        if (!com.dwurdy.straja.domain.model.DecisionWords.is(decision,
                com.dwurdy.straja.domain.model.DecisionWords.COMPLAINT_RESOLVE)) {
            player.refuse("straja.complaint.pick_action", "straja.remedy.fix_retry");
            return false;
        }
        if (!"SATISFIED".equals(complaint.complainantDecision) && !players.isCommissioner(player)) {
            player.refuse("straja.complaint.wait_complainant", "straja.remedy.wait");
            return false;
        }
        int configuredReward = reward == null ? rewardSuggestion(complaint) : reward;
        int maximum = Math.max(0, p().complaintMaxReward);
        if (configuredReward < 0 || configuredReward > maximum) {
            player.refuse("straja.complaint.reward_invalid", "straja.remedy.fix_retry", maximum);
            return false;
        }
        if (!reserveBudget(player, configuredReward, data)) return false;
        complaint.status = "CLOSED";
        complaint.resolution = "RESOLVED";
        complaint.reviewedBy = player.name();
        complaint.reviewedByUuid = player.uuid().toString();
        complaint.closedAt = now();
        complaint.rewardTotal = configuredReward;
        complaint.rewardStatus = configuredReward > 0 ? "PENDING" : "NONE";
        complaint.rewardApprovedAt = now();
        complaint.rewardApprovedBy = player.name();
        complaint.rewardBudgetKey = (now() / DAY_MS) + ":" + player.uuid();
        complaint.rewardBudgetAmount = configuredReward;
        complaint.rewardBudgetStatus = configuredReward > 0 ? "RESERVED" : "NONE";
        deliverReward(data, complaint);
        ctx.complaints().write(data);
        audit.record(AuditActions.COMPLAINT_CLOSE, player.name(), player.uuid().toString(), complaint.complainant, complaint.complainantUuid, AuditResults.SUCCESS, "resolved_and_reviewed complaintId=" + complaint.id + " reward=" + configuredReward);
        player.tell(Tr.t("Dosarul %s a fost închis. Reward calculat: %s monede; livrare: %s.", complaint.id,
                configuredReward, complaint.rewardStatus));
        return true;
    }
}
