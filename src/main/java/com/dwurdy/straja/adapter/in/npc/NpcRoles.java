package com.dwurdy.straja.adapter.in.npc;

import com.dwurdy.straja.adapter.in.PlayerLanguage;
import com.dwurdy.straja.domain.model.Tr;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import com.dwurdy.straja.adapter.in.form.FormSessionBridge;
import com.dwurdy.straja.application.port.in.FormSessionUseCase;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;

import static com.dwurdy.straja.adapter.in.StrajaText.refusal;
import com.dwurdy.straja.domain.model.Text;
import com.dwurdy.straja.domain.model.FormField;

/**
 * Registry of Straja NPC roles. Role assignment is explicit and persistent on
 * the entity; this class maps role IDs to behavior.
 */
public final class NpcRoles {
    public static final String RECEPTIONIST = "receptionist";
    public static final String INSPECTOR = "inspector";
    public static final String SECRETARY = "secretary";
    public static final String JAILER = "jailer";
    public static final String ARCHIVIST = "archivist";
    public static final String TRAINER = "trainer";
    public static final String RECRUITER = "recruiter";
    public static final String ARMORER = "armorer";
    public static final String COMMANDER = "comandant";
    public static final String PATRULIER = "patrulier";

    private static final Set<String> KNOWN =
            Set.of(RECEPTIONIST, SECRETARY, JAILER, ARCHIVIST, TRAINER, RECRUITER,
                    ARMORER, INSPECTOR, COMMANDER, PATRULIER);

    private NpcRoles() {}

    public static boolean isKnown(String roleId) {
        return KNOWN.contains(roleId);
    }

    public static Set<String> knownRoles() {
        return KNOWN;
    }

    /** Handles the implicit Secretary book action before the normal dialog. */
    public static boolean trySecretaryBookCopy(
            String roleId, com.dwurdy.straja.application.port.out.PlayerGateway player) {
        if (!SECRETARY.equals(roleId) || player == null) return false;
        var runtime = com.dwurdy.straja.bootstrap.StrajaRuntime.get();
        if (runtime == null) return false;
        return runtime.secretaryRoleplay().copyHeldBook(player)
                != com.dwurdy.straja.application.port.out.PlayerGateway.BookCopyResult.NOT_A_BOOK;
    }

    public static void interact(String roleId, Player player, ServerLevel level) {
        var ordered = PlayerLanguage.build(player, () -> orderedSurfaceFor(roleId, player, level));
        // The chest-menu desk is the primary surface; the chat guidance stays
        // the fallback for virtual/headless players and when menus are off.
        if (com.dwurdy.straja.adapter.in.menu.DeskMenuService.tryOpen(
                player, roleId, ordered)) {
            return;
        }
        sendGuidance(player, ordered.surface());
    }

    /** The NPC interaction itself is deliberately guidance-only; buttons dispatch separately. */
    static Component guidanceComponent(String roleId) {
        return guidanceComponent(NpcPlayerSurface.surfaceFor(roleId), null);
    }

    /**
     * Observable contract of {@link #interact}: the primary-page action ids a
     * player would see on this NPC right now, in display order. Lets tests
     * assert the state-ordered surface without replaying chat components.
     */
    public static List<String> orderedActionIds(String roleId, Player player, ServerLevel level) {
        return orderedSurfaceFor(roleId, player, level)
                .surface().actions().stream()
                .map(NpcPlayerSurface.ChatAction::actionId).toList();
    }

    /** The «Mai multe…» overflow action ids for the same player and role. */
    public static List<String> overflowActionIds(String roleId, Player player, ServerLevel level) {
        return orderedSurfaceFor(roleId, player, level).overflow().stream()
                .map(NpcPlayerSurface.ChatAction::actionId).toList();
    }

    /**
     * Desk-menu seam: the ordered surface for this player and role, recomputed
     * fresh on every call so stale dynamic actions disappear — the same
     * freshness {@code isStillValidForPlayer} re-checks on dispatch.
     */
    public static NpcPlayerSurface.OrderedSurface orderedSurfaceFor(
            String roleId, Player player, ServerLevel level) {
        var runtime = com.dwurdy.straja.bootstrap.StrajaRuntime.get();
        if (runtime == null) {
            return new NpcPlayerSurface.OrderedSurface(
                    NpcPlayerSurface.interactionPlan(roleId).surface(), List.of());
        }
        var gw = gateway(player, level);
        return NpcPlayerSurface.orderedFor(roleId, stateAwareActions(roleId, runtime, gw),
                faqContext(runtime, gw), action -> DisabledFeatures.hides(runtime.policies(), action));
    }

    /**
     * Desk-menu seam: the shared FAQ context built exactly as {@link #interact}
     * builds it — surface ordering and FAQ gating classify players identically.
     */
    public static NpcFaqSurface.Context faqContextFor(Player player, ServerLevel level) {
        var runtime = com.dwurdy.straja.bootstrap.StrajaRuntime.get();
        if (runtime == null || player == null || level == null) {
            return NpcFaqSurface.Context.from(null, false, null);
        }
        return faqContext(runtime, gateway(player, level));
    }

    private static Component guidanceComponent(NpcPlayerSurface.RoleSurface surface, Player player) {
        String head = surface.title();
        if (!surface.guidance().isBlank()) {
            head = head.isBlank() ? surface.guidance() : head + ": " + surface.guidance();
        }
        MutableComponent message = head.isBlank() ? Component.empty() : Component.literal(Text.STRAJA_PREFIX + head);
        for (NpcPlayerSurface.ChatAction action : surface.actions()) {
            MutableComponent label = (action.labelKey() == null
                    ? Component.literal("[" + action.label() + "]")
                    : Component.translatableWithFallback(action.labelKey(), "[" + action.label() + "]"))
                    .withStyle(style -> style
                    .withColor(ChatFormatting.AQUA)
                    .withUnderlined(true)
                    .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                            Component.literal(Tr.t("Click to open.")))));
            if (player != null) {
                label.withStyle(style -> style.withClickEvent(new ClickEvent(
                        ClickEvent.Action.RUN_COMMAND,
                        NpcInteractionService.issueActionCommand(player, action))));
            }
            if (!message.getString().isEmpty()) message.append(Component.literal(" "));
            message.append(label);
        }
        return message;
    }

    private static void sendGuidance(Player player, NpcPlayerSurface.RoleSurface surface) {
        player.sendSystemMessage(guidanceComponent(surface, player));
    }

    public static boolean performAction(String actionId, Player player, ServerLevel level) {
        if (actionId == null || player == null || level == null) return false;
        var runtime = com.dwurdy.straja.bootstrap.StrajaRuntime.get();
        if (runtime == null) return false;
        var gw = gateway(player, level);
        var parameterized = NpcPlayerSurface.parseActionId(actionId);
        if (parameterized.isPresent()) {
            return performParameterizedAction(parameterized.get(), player, level, runtime, gw);
        }
        return ANSWERS.contains(actionId)
                ? PlayerLanguage.build(player, () -> performAction(actionId, player, level, runtime, gw))
                : performAction(actionId, player, level, runtime, gw);
    }

    /**
     * Actions that only answer the player who clicked. They change no record,
     * so the answer comes in that player's language.
     */
    private static final Set<String> ANSWERS = Set.of(
            "rules", "guard-status", "v2-personnel-status", "v2-promotion-status", "v2-document-status",
            "v2-equipment-status", "v2-campaign-status", "trades-list", "training-progress",
            "incident-list", "dispatch-board", "duty-roster", "bolo-list", "reputation-self",
            "arrest-record", "arrest-record-admin", "evidence-list", "armory-status", "army-status",
            "army-history", "mission-list", "mission-draft-status", "mission-template-list",
            "cuffs-status", "prison-status", "downed-status", "job-status", "camp-status",
            "debt-status", "manhunt-board", "transfer-board", "bounty-board", "fine-list",
            "identity-list", "fine-task-list", "fine-draft-status", "fine-appeal-list",
            "delegation-ledger", "complaint-list", "room-status", "archive-list", "report-status",
            "report-review-list", "audience-status", "audience-review-list", "admin-personnel",
            "admin-roster", "admin-policies", "admin-emergency-status", "parole-status", "parole-docket");

    private static boolean performAction(String actionId, Player player, ServerLevel level,
                                         com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                         com.dwurdy.straja.application.port.out.PlayerGateway gw) {
        switch (actionId) {
            case "rules" -> runtime.guardDuty().showRules(gw);
            case "guard-status" -> runtime.guardDuty().showStatus(gw);
            case "v2-personnel-status" -> tellV2Personnel(runtime, gw);
            case "v2-promotion-status" -> tellV2Promotion(runtime, gw);
            case "v2-document-status" -> tellV2Documents(runtime, gw);
            case "v2-equipment-status" -> tellV2Equipment(runtime, gw);
            case "v2-campaign-status" -> tellV2Campaigns(runtime, gw);
            case "v2-professional-work" -> tellV2ProfessionalWork(player, runtime, gw);
            case "trades-list" -> tellTradesEnroll(player, runtime, gw);
            case "trades-promote" -> requestTradesPromotion(player, runtime, gw);
            case "application-submit" -> runtime.guardRecruitment().applyForStraja(gw);
            case "recruit" -> runtime.guardRecruitment().recruit(gw);
            case "quiz-answer" -> openQuizForm(player, level, runtime, gw);
            case "training-progress" -> runtime.guardRecruitment().showProgress(gw);
            case "training-promote" -> runtime.guardRecruitment().requestPromotion(gw);
            case "training-manual" -> runtime.guardRecruitment().giveManual(gw);
            case "faction-declare" -> openFactionForm(player, runtime, gw);
            case "incident-report" -> openIncidentForm(player, runtime);
            case "bolo-create" -> openBoloForm(player, runtime);
            case "incident-list" -> tellIncidents(runtime, gw);
            case "dispatch-board" -> tellDispatchBoard(runtime, gw, player);
            case "duty-roster" -> tellRoster(runtime, gw);
            case "bolo-list" -> tellBolos(runtime, gw);
            case "reputation-self" -> tellReputation(runtime, gw);
            case "arrest-record" -> tellArrestRecord(runtime, gw);
            case "arrest-record-admin" -> tellArrestRecords(runtime, gw);
            case "evidence-list" -> tellEvidence(runtime, gw);
            case "evidence-case-view" -> openEvidenceCaseViewForm(player);
            case "arrest-handoff" -> openArrestHandoffForm(player);
            case "reputation-view" -> openReputationViewForm(player);
            case "reputation-correction" -> openReputationCorrectionForm(player);
            case "duty-start" -> runtime.guardDuty().startDuty(gw);
            case "duty-stop" -> runtime.guardDuty().stopDuty(gw);
            case "work-start" -> runtime.guardDuty().startWorkShift(gw);
            case "duty-salary" -> runtime.guardDuty().salary(gw);
            case "duty-coins" -> runtime.guardDuty().coins(gw);
            case "duty-food" -> runtime.guardDuty().food(gw);
            case "duty-kit" -> runtime.guardDuty().kit(gw);
            case "armory-status" -> {
                var offers = runtime.armory().offers(gw);
                if (offers.isEmpty()) {
                    gw.refuse("straja.armorer.no_items", "straja.remedy.wait");
                } else {
                    gw.tell(Tr.t("Armorer stock: %s", offers.stream()
                            .filter(o -> !o.reserve())
                            .map(o -> Tr.t("%s× %s = %s coins", o.count(), o.itemId(), o.cost()))
                            .collect(java.util.stream.Collectors.joining("; "))));
                    gw.tell(Tr.t("Reserves (requisition points): %s", offers.stream()
                            .filter(com.dwurdy.straja.application.port.in.ArmoryUseCase.Offer::reserve)
                            .map(o -> Tr.t("%s× %s = %s pts", o.count(), o.itemId(), o.cost()))
                            .collect(java.util.stream.Collectors.joining("; "))));
                }
            }
            case "army-enlist" -> armyEnlist(runtime, gw);
            case "army-status" -> tellArmyStatus(runtime, gw);
            case "army-history" -> tellArmyHistory(runtime, gw);
            case "army-signup" -> armySignup(runtime, gw);
            case "army-report" -> armyReport(runtime, gw);
            case "army-leave" -> armyLeaveAsk(runtime, player, gw);
            case "army-leave-confirm" -> armyLeave(runtime, gw);
            case "army-plan-instructie" -> armyPlan(runtime, gw,
                    com.dwurdy.straja.domain.model.ArmyOperation.Kind.TRAINING);
            case "army-plan-patrula" -> armyPlan(runtime, gw,
                    com.dwurdy.straja.domain.model.ArmyOperation.Kind.PATROL);
            case "army-plan-exercitiu" -> armyPlan(runtime, gw,
                    com.dwurdy.straja.domain.model.ArmyOperation.Kind.EXERCISE);
            case "resignation-start" -> runtime.guardDuty().beginResignation(gw);
            case "resignation-confirm" -> runtime.guardDuty().confirmResignation(gw);
            case "resignation-cancel" -> runtime.guardDuty().cancelResignation(gw);
            case "rejoin" -> runtime.guardDuty().rejoin(gw);
            case "mission-list" -> runtime.missionRoleplay().list(gw);
            case "mission-carnet" -> runtime.missionRoleplay().giveCarnet(gw);
            case "mission-draft-status" -> runtime.missionRoleplay().draftStatus(gw);
            case "mission-draft-sign" -> runtime.missionRoleplay().draftSign(gw);
            case "mission-draft-package" -> runtime.missionRoleplay().draftPackage(gw);
            case "mission-draft-write" -> openMissionForm(player, runtime, gw,
                    com.dwurdy.straja.application.port.in.MissionRoleplayUseCase.Action.DRAFT_WRITE, "");
            case "mission-draft-scope" -> openMissionForm(player, runtime, gw,
                    com.dwurdy.straja.application.port.in.MissionRoleplayUseCase.Action.DRAFT_SCOPE, "");
            case "mission-template-list" -> runtime.missionRoleplay().templateList(gw);
            case "mission-budget-adjust" -> openMissionForm(player, runtime, gw,
                    com.dwurdy.straja.application.port.in.MissionRoleplayUseCase.Action.ADJUST_BUDGET, "");
            case "cuffs-status" -> runtime.custodyRoleplay().cuffStatus(gw);
            case "prison-status" -> runtime.prisonRoleplay().status(gw);
            case "downed-status" -> runtime.custodyRoleplay().downedStatus(gw);
            case "custody-remove-head-sack" -> runtime.custodyRoleplay().removeHeadSack(gw);
            case "custody-wake-downed" -> runtime.custodyRoleplay().wakeDowned(gw, "jailer_npc");
            case "cuffs-item" -> runtime.custodyRoleplay().giveCuffs(gw);
            // Timed consent answers — minted as clickable links on the notice;
            // each service drops and re-verifies the clicker's own pending offer.
            case "bribe-accept" -> runtime.escapes().bribeAnswer(gw, true);
            case "bribe-decline" -> runtime.escapes().bribeAnswer(gw, false);
            case "trade-accept" -> runtime.prisonJobs().tradeAnswer(gw, true);
            case "trade-decline" -> runtime.prisonJobs().tradeAnswer(gw, false);
            // FUN-9/10 detention loop — the jailer desk's typed-command
            // parity rows. Statuses dump to chat, offers/postings ride the
            // native form, money moves behind the desk's YES/NO page.
            case "job-status" -> runtime.prisonJobs().jobStatus(gw);
            case "camp-status" -> runtime.laborCamps().status(gw, "");
            case "trade-offer" -> openTradeOfferForm(player, runtime, gw);
            case "iou-issue" -> openIouForm(player, runtime, gw);
            case "bribe-offer" -> runtime.escapes().bribe(gw);
            case "debt-status" -> runtime.debt().showDebt(gw, gw.name());
            case "debt-pay" -> runtime.debt().payContribution(
                    gw, gw.name(), null, "CONTRIBUTION", null);
            case "bail-pay" -> runtime.bounties().payBail(gw, gw.name(), null);
            case "bail-other" -> openBailForm(player, runtime, gw);
            case "surrender" -> runtime.bounties().surrender(gw);
            case "cell-search" -> runtime.escapes().inspect(gw);
            case "manhunt-board" -> manhuntBoard(player, runtime, gw);
            case "transfer-board" -> transferBoard(player, runtime, gw);
            case "bounty-board" -> bountyBoard(player, runtime, gw);
            case "bounty-post" -> openBountyForm(player, runtime, gw);
            case "inspect-player" -> openInspectForm(player, runtime, gw);
            case "absence-declare" -> openAbsenceForm(player, runtime, gw);
            case "fine-list" -> runtime.fineRoleplay().listFines(gw);
            case "identity-request" -> runtime.identityCards().request(gw);
            case "identity-list" -> runtime.identityCards().list(gw);
            case "fine-task-list" -> runtime.fineRoleplay().listTasks(gw);
            case "fine-draft-status" -> gw.tell(runtime.fineRoleplay().draftText(gw));
            case "fine-appeal-list" -> runtime.fineRoleplay().listAppeals(gw);
            case "fine-draft-write" -> openFineForm(player, runtime, gw,
                    com.dwurdy.straja.application.port.in.FineRoleplayUseCase.Action.DRAFT_WRITE, "");
            case "fine-warrant" -> openFineForm(player, runtime, gw,
                    com.dwurdy.straja.application.port.in.FineRoleplayUseCase.Action.HEARING_WARRANT, "");
            case "delegation-ledger" -> tellDelegationLedger(runtime, gw);
            case "complaint-list" -> runtime.complaintRoleplay().list(gw);
            case "complaint-submit" -> openComplaintForm(player, runtime, gw,
                    com.dwurdy.straja.application.port.in.ComplaintRoleplayUseCase.Action.SUBMIT, "");
            case "room-status" -> runtime.roomRoleplay().status(gw);
            case "room-release" -> runtime.roomRoleplay().releaseFor(gw);
            case "archive-list" -> runtime.archiveRoleplay().listFolders(gw);
            case "archive-folder-create" -> openArchiveForm(player, runtime, gw,
                    com.dwurdy.straja.application.port.in.ArchiveRoleplayUseCase.Action.CREATE_FOLDER, "");
            case "report-submit" -> openReportSubmitForm(player, runtime, gw);
            case "report-status" -> runtime.reportRoleplay().status(gw);
            case "report-review-list" -> runtime.reportRoleplay().listForReview(gw);
            case "petition-request" -> openPetitionRequestForm(player, runtime, gw);
            case "audience-request" -> openAudienceRequestForm(player, runtime, gw);
            case "audience-status" -> runtime.audienceRoleplay().status(gw);
            case "audience-review-list" -> runtime.audienceRoleplay().listForReview(gw);
            case "admin-personnel" -> runtime.adminRoleplay().personnel(gw);
            case "admin-roster" -> runtime.adminRoleplay().activeRoster(gw);
            case "admin-authorize" -> openAdminForm(player, runtime, gw,
                    com.dwurdy.straja.application.port.in.AdminRoleplayUseCase.Action.AUTHORIZE, "");
            case "admin-policies" -> runtime.adminRoleplay().policyList(gw);
            case "admin-policy-set" -> openAdminForm(player, runtime, gw,
                    com.dwurdy.straja.application.port.in.AdminRoleplayUseCase.Action.POLICY_SET, "");
            case "admin-emergency-status" -> runtime.adminRoleplay().emergencyStatus(gw);
            case "admin-emergency-alert" -> openAdminForm(player, runtime, gw,
                    com.dwurdy.straja.application.port.in.AdminRoleplayUseCase.Action.EMERGENCY_ALERT, "");
            case "admin-emergency-start" -> openAdminForm(player, runtime, gw,
                    com.dwurdy.straja.application.port.in.AdminRoleplayUseCase.Action.EMERGENCY_START, "");
            case "admin-emergency-end" -> runtime.adminRoleplay().emergencyEnd(gw);
            case "tool-cell-confirm" -> runtime.adminTools().cellConfirm(gw);
            case "tool-survey-all" -> runtime.adminTools().surveyStampAllMissing(gw);
            // FUN-11 parole surface: the jailer desk covers the whole loop —
            // status, filing, advocacy, bail and the parolee check-in. The
            // desk renders status/docket as live pages; the chat path prints.
            case "parole-status" -> runtime.parole().status(gw);
            case "parole-file" -> openParoleFileForm(player, runtime, gw, "PAROLE");
            case "parole-appeal" -> openParoleFileForm(player, runtime, gw, "APPEAL");
            case "parole-advocate" -> openParoleAdvocateForm(player, runtime, gw);
            case "parole-checkin" -> runtime.parole().checkIn(gw);
            case "parole-settle" -> runtime.parole().settle(gw);
            case "parole-docket" -> runtime.parole().docket(gw);
            // #248 — the native inspector booth: the clicked surface carried
            // no entity reference, so the nearest inspector NPC in range owns
            // the ceiling (its registry expertise tag + display name).
            case "inspect-documents" -> inspectDocumentsAt(player, level, runtime, gw);
            default -> { return false; }
        }
        return true;
    }

    /**
     * #248 — resolves the clicked "Prezint documentele la control" action to
     * the nearest inspector NPC within booth range; that NPC's registry
     * expertise tag sets the detection ceiling. Returns false when no
     * inspector is close enough to be the NPC the player just talked to.
     */
    private static boolean inspectDocumentsAt(Player player, ServerLevel level,
                                              com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                              com.dwurdy.straja.application.port.out.PlayerGateway gw) {
        double radius = 8.0;
        var box = player.getBoundingBox().inflate(radius);
        StrajaNpcEntity nearest = null;
        double best = radius * radius;
        for (StrajaNpcEntity npc : level.getEntitiesOfClass(
                StrajaNpcEntity.class, box, e -> INSPECTOR.equals(e.getRoleId()))) {
            double d = npc.distanceToSqr(player);
            if (d < best) { best = d; nearest = npc; }
        }
        if (nearest == null) return false;
        var registration = runtime.npcRegistry() != null
                ? runtime.npcRegistry().registration(nearest.getStringUUID()) : null;
        var expertise = com.dwurdy.straja.application.service.ForgeryDetectionService
                .expertiseOf(registration == null ? "" : registration.expertise());
        String npcName = registration == null || registration.displayName() == null
                || registration.displayName().isBlank() ? Tr.t("The Inspector") : registration.displayName();
        runtime.forgeryDetection().npcInspect(gw, expertise, npcName,
                runtime.seizure(), runtime.bolos());
        return true;
    }

    private static void tellV2Personnel(com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                        com.dwurdy.straja.application.port.out.PlayerGateway player) {
        var record = runtime.v2Personnel().find(player.uuid().toString());
        if (record == null) {
            player.refuse("straja.npc.v2_unprojected", "straja.remedy.reception");
            return;
        }
        String gradeName = record.careerGrade == null ? "-"
                : runtime.policies().rankName(record.careerGrade);
        player.tell(Tr.t("Record: %s | %s | %s | %s | station: %s | version: %s", record.serviceNumber,
                record.membershipStatus, gradeName, record.employmentMode, record.homeStationId,
                record.version));
        // Announced weekly minimum: the member sees their own standing and
        // how to stay compliant — log in weekly or file /straja absence.
        long inactivityWindow = (long) runtime.policies().weeklyInactivityDays * 86_400_000L;
        var activity = runtime.v2Personnel().activityState(record, runtime.nowMillis(), inactivityWindow);
        switch (activity) {
            case NOTICED_ABSENT -> player.tell(Tr.t("Activity: announced absence until %s", java.time.format.DateTimeFormatter.ISO_LOCAL_DATE.format(
                            java.time.Instant.ofEpochMilli(record.absentUntil)
                                    .atZone(java.time.ZoneId.systemDefault()))));
            case INACTIVE -> player.tell(Tr.t("Activity: INACTIVE: no attendance in the last %s days. Start a shift or talk to Command.",
                    runtime.policies().weeklyInactivityDays));
            case UNOBSERVED -> player.tell(Tr.t("Activity: not recorded yet; your first attendance starts the weekly count."));
            case ACTIVE -> player.tell(Tr.t("Activity: in good standing (weekly minimum: one attendance every %s days).", runtime.policies().weeklyInactivityDays));
        }
        // Announced officer-corps postings: section leadership and
        // specialist desks assigned by Comandament.
        long nowPost = runtime.nowMillis();
        record.appointments.stream()
                .filter(a -> a.type == com.dwurdy.straja.domain.model.AppointmentType.POSTING
                        && a.activeAt(nowPost))
                .forEach(a -> player.tell(Tr.t("Assignment: %s%s%s", a.postTitle,
                        (a.stationId.isBlank() ? "" : " @ " + a.stationId),
                        (a.jurisdiction.isBlank() ? "" : " (" + a.jurisdiction + ")"))));
    }

    private static void tellV2Promotion(com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                        com.dwurdy.straja.application.port.out.PlayerGateway player) {
        var applications = runtime.v2Promotions().all().stream()
                .filter(application -> player.uuid().toString().equals(application.subjectUuid))
                .toList();
        if (applications.isEmpty()) {
            player.refuse("straja.npc.no_promotion", "straja.remedy.ask_commissioner");
            return;
        }
        applications.forEach(application -> {
            player.tell(Tr.t("Promotion %s: %s → %s | %s%s", application.applicationId,
                    runtime.policies().rankName(application.fromGrade),
                    runtime.policies().rankName(application.targetGrade), application.status, (application.decisionReason.isBlank() ? ""
                            : Tr.t(" | reason: %s", application.decisionReason))));
        });
    }

    private static void tellV2Documents(com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                        com.dwurdy.straja.application.port.out.PlayerGateway player) {
        var documents = runtime.v2Documents().documents().stream()
                .filter(document -> player.uuid().toString().equals(document.subject))
                .toList();
        player.tell(documents.isEmpty() ? Tr.t("You have no documents issued.") : Tr.t("Active documents: %s",
                documents.size()));
        documents.forEach(document -> player.tell(document.documentId + " | " + document.type + " | " + document.status));
    }

    private static void tellV2Equipment(com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                        com.dwurdy.straja.application.port.out.PlayerGateway player) {
        var obligations = runtime.v2EquipmentLedger().obligationsFor(player.uuid().toString());
        player.tell(obligations.isEmpty() ? Tr.t("You have no obligations in the equipment registry.")
                : Tr.t("Equipment obligations: %s", obligations.size()));
        obligations.forEach(obligation -> player.tell(obligation.itemId + " "
                + obligation.outstandingQuantity + "/" + obligation.issuedQuantity + " | " + obligation.status));
    }

    private static void tellV2Campaigns(com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                        com.dwurdy.straja.application.port.out.PlayerGateway player) {
        var active = runtime.v2Campaigns().all().stream()
                .filter(campaign -> campaign.status == com.dwurdy.straja.domain.model.MissionCampaign.CampaignStatus.ACTIVE)
                .toList();
        player.tell(active.isEmpty() ? Tr.t("There are no active campaigns.") : Tr.t("Active campaigns: %s",
                active.size()));
        active.forEach(campaign -> player.tell(Tr.t("%s | %s | quota %s/%s", campaign.campaignId,
                campaign.type, campaign.quantityAccepted, campaign.globalQuota)));
    }

    private static void tellV2ProfessionalWork(Player mcPlayer,
                                               com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                               com.dwurdy.straja.application.port.out.PlayerGateway player) {
        var mission = publishV2Offer(runtime, player);
        if (mission == null) return;
        if (mcPlayer instanceof ServerPlayer serverPlayer) {
            sendToolPrompt(serverPlayer,
                    Component.literal(Tr.t("Professional offer %s: %s", mission.id, mission.objective)),
                    Component.literal(Tr.t("Accept")),
                    "v2-mission-claim:" + mission.id);
        } else {
            player.tell(Tr.t("Professional offer: %s: %s (due %s).", mission.id,
                    mission.objective, mission.dueAt));
        }
    }

    /**
     * Publishes today's generated professional offer, or null after telling
     * the refusal — shared by the chat prompt and the desk claim page so the
     * publish gate lives in exactly one place.
     */
    public static com.dwurdy.straja.domain.model.Mission publishV2Offer(
            com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
            com.dwurdy.straja.application.port.out.PlayerGateway player) {
        var personnel = runtime.v2Personnel().find(player.uuid().toString());
        if (personnel == null || personnel.professions == null || personnel.professions.isEmpty()) {
            player.refuse("straja.npc.no_profession", "straja.remedy.ask_commissioner");
            return null;
        }
        String profession = personnel.professions.get(0).toUpperCase(java.util.Locale.ROOT);
        if (!runtime.v2Generators().professions().contains(profession)) {
            player.refuse("straja.npc.profession_inactive", "straja.remedy.ask_commissioner", profession);
            return null;
        }
        try {
            long now = runtime.nowMillis();
            return runtime.v2Generators().publishFor(profession, player.uuid().toString(),
                    personnel.homeStationId, "", now,
                    "generator:" + profession + ":" + player.uuid() + ":" + (now / 86_400_000L),
                    runtime.v2Missions());
        } catch (RuntimeException error) {
            player.refuse("straja.npc.no_offer", "straja.remedy.wait", error.getMessage());
            return null;
        }
    }

    private static void claimV2Mission(com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                       com.dwurdy.straja.application.port.out.PlayerGateway gw,
                                       String missionId) {
        try {
            var mission = runtime.v2Missions().claim(gw.uuid().toString(), missionId);
            gw.tell(Tr.t("Mission accepted: %s: %s (+%s service points on completion).", mission.id,
                    mission.objective, mission.xpReward));
        } catch (IllegalStateException | IllegalArgumentException e) {
            gw.refuse("straja.npc.action_stale_mission", "straja.remedy.retry");
        }
    }

    /**
     * Meseriași entry point: lists the registered professions as one clickable
     * enroll button each. Sworn Străjer members are told to use the Comisar
     * track transfer instead of enrolling here.
     */
    private static void tellTradesEnroll(Player player,
                                         com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                         com.dwurdy.straja.application.port.out.PlayerGateway gw) {
        var professions = tradesFor(runtime, gw);
        if (professions == null) {
            tellTradesRefusal(runtime, gw);
            return;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            gw.tell(String.join(", ", professions));
            return;
        }
        serverPlayer.sendSystemMessage(Component.translatable("straja.trades.list.header"));
        for (String profession : professions) {
            sendToolPrompt(serverPlayer,
                    Component.translatable("straja.trades.profession",
                            profession.toLowerCase(java.util.Locale.ROOT)),
                    Component.translatable("straja.trades.enroll.button"),
                    "trades-enroll:" + profession);
        }
        var open = runtime.v2JoinRequests().findOpen(gw.uuid().toString());
        if (open != null) {
            serverPlayer.sendSystemMessage(Component.translatable(
                    "straja.trades.pending", open.requestId));
        }
    }

    /**
     * The professions this player may enrol in — null when the enrolment gate
     * refuses (sworn members transfer through the Comisar; suspended and
     * terminated members stay out). The desk renders the list as tiles; the
     * refusal here stays silent so the caller picks tell-vs-render.
     */
    public static List<String> tradesFor(
            com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
            com.dwurdy.straja.application.port.out.PlayerGateway gw) {
        var personnel = runtime.v2Personnel().find(gw.uuid().toString());
        if (personnel != null && personnel.active()
                && personnel.careerGrade != null && !personnel.careerGrade.isProfessional()) {
            return null;
        }
        if (personnel != null && (personnel.membershipStatus
                == com.dwurdy.straja.domain.model.PersonnelStatus.SUSPENDED
                || personnel.membershipStatus
                        == com.dwurdy.straja.domain.model.PersonnelStatus.TERMINATED)) {
            return null;
        }
        var professions = new java.util.TreeSet<>(runtime.v2Generators().professions());
        return professions.isEmpty() ? null : List.copyOf(professions);
    }

    /** The refusal {@link #tradesFor} stays silent about — told once per path. */
    private static void tellTradesRefusal(
            com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
            com.dwurdy.straja.application.port.out.PlayerGateway gw) {
        var personnel = runtime.v2Personnel().find(gw.uuid().toString());
        if (personnel != null && personnel.active()
                && personnel.careerGrade != null && !personnel.careerGrade.isProfessional()) {
            gw.refuse("straja.trades.refused.sworn", "straja.remedy.ask_commissioner");
            return;
        }
        if (personnel != null && (personnel.membershipStatus
                == com.dwurdy.straja.domain.model.PersonnelStatus.SUSPENDED
                || personnel.membershipStatus
                        == com.dwurdy.straja.domain.model.PersonnelStatus.TERMINATED)) {
            gw.refuse("straja.trades.refused.status", "straja.remedy.ask_commissioner");
            return;
        }
        gw.refuse("straja.trades.none", "straja.remedy.wait");
    }

    /**
     * Trades advancement request: submits the next professional grade (Ziler →
     * Meseriaș → Maistru) as a promotion application. The Comisar reviews and
     * approves it through the standard promotion pipeline; approval upgrades
     * the member to full-time employment for the upper grades.
     */
    private static void requestTradesPromotion(Player player,
                                               com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                               com.dwurdy.straja.application.port.out.PlayerGateway gw) {
        var personnel = runtime.v2Personnel().find(gw.uuid().toString());
        if (personnel == null || !personnel.active() || personnel.careerGrade == null
                || !personnel.careerGrade.isProfessional()) {
            gw.refuse("straja.trades.promote.not_member", "straja.remedy.retry");
            return;
        }
        var next = personnel.careerGrade.nextGrade();
        if (next == null) {
            gw.refuse("straja.trades.promote.max", "straja.remedy.status");
            return;
        }
        // The shared petition path re-derives the same target, applies the
        // service-block gate with its earn-more remedy, and files the ask —
        // reviewers stamp it through the standard promotion pipeline.
        runtime.guardRecruitment().requestPetition(gw, "");
    }

    /**
     * Trades enrollment is petition-gated: clicking a profession opens the
     * work-petition form instead of enrolling directly. The Comisar reviews
     * it at this same desk; approval creates the part-time Zilier record.
     */
    private static void openJoinRequestForm(Player player,
                                            com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                            com.dwurdy.straja.application.port.out.PlayerGateway gw,
                                            String profession) {
        String normalized = com.dwurdy.straja.domain.model.Text.normalize(profession);
        if (!runtime.v2Generators().professions().contains(normalized)) {
            gw.refuse("straja.trades.refused.unknown", "straja.remedy.fix_retry");
            return;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) return;
        com.dwurdy.straja.adapter.in.form.FormSessionBridge.open(serverPlayer,
                new com.dwurdy.straja.application.port.in.FormSessionUseCase.Request(
                        com.dwurdy.straja.application.port.in.FormSessionUseCase.Action.JOIN_REQUEST,
                        normalized,
                        Tr.t("Job request: %s",
                                com.dwurdy.straja.domain.model.Text.displayLower(normalized)),
                        Tr.t("Write why you want to join the trades (optional)."),
                        java.util.List.of(new com.dwurdy.straja.application.port.in.FormSessionUseCase.Field(
                                FormField.REASON, Tr.t("Reason"),
                                com.dwurdy.straja.domain.model.Text.REASON_LIMIT, true, false))));
    }

    /** Hands the reviewer a written book with the work-petition text. */
    private static boolean readJoinRequest(Player player,
                                           com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                           com.dwurdy.straja.application.port.out.PlayerGateway gw,
                                           String recordId) {
        if (!runtime.playerQueries().isCommissioner(gw)) {
            player.sendSystemMessage(refusal("straja.audience.decide_commissioner", "straja.remedy.ask_commissioner"));
            return true;
        }
        var request = runtime.v2JoinRequests().find(recordId);
        if (request == null || request.status
                != com.dwurdy.straja.domain.model.JoinRequestStatus.PENDING) {
            player.sendSystemMessage(refusal("straja.join.gone", "straja.remedy.retry"));
            return true;
        }
        String subjectName = runtime.playerQueries().displayName(request.subjectUuid);
        gw.giveWrittenBook(Tr.t("Request %s", request.requestId), Tr.t("Straja Reception"),
                java.util.List.of(
                        Tr.t("Job request\n\nID: %s\nApplicant: %s\nTrade: %s", request.requestId,
                                subjectName,
                                com.dwurdy.straja.domain.model.Text.displayLower(request.profession)),
                        Tr.t("Applicant's reason:\n\n%s", (request.reason.isBlank()
                                        ? Tr.t("(no written reason)") : request.reason))));
        return true;
    }

    private static boolean openJoinReviewForm(Player player,
                                              com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                              com.dwurdy.straja.application.port.out.PlayerGateway gw,
                                              String recordId) {
        if (!runtime.playerQueries().isCommissioner(gw)) {
            player.sendSystemMessage(refusal("straja.audience.decide_commissioner", "straja.remedy.ask_commissioner"));
            return true;
        }
        var request = runtime.v2JoinRequests().find(recordId);
        if (request == null || request.status
                != com.dwurdy.straja.domain.model.JoinRequestStatus.PENDING) {
            player.sendSystemMessage(refusal("straja.join.gone", "straja.remedy.retry"));
            return true;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) return true;
        // Same click contract as promotion petitions: book first, then the
        // decision form bound to the version just read.
        readJoinRequest(player, runtime, gw, recordId);
        FormSessionBridge.open(serverPlayer, FormSessionUseCase.decisionReview(
                FormSessionUseCase.Action.JOIN_REVIEW,
                com.dwurdy.straja.domain.model.ReviewRef.encode(request.requestId, request.version),
                request.requestId));
        return true;
    }

    private static boolean performParameterizedAction(NpcPlayerSurface.ActionRef action,
                                                       Player player, ServerLevel level,
                                                       com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                                       com.dwurdy.straja.application.port.out.PlayerGateway gw) {
        String operation = action.operation();
        String id = action.recordId();
        // FUN-1: dynamic order-issue ops ("delegation-order-<ACTION>:<filter>")
        // re-gate authority and mode inside the service on every click.
        if (operation != null && operation.startsWith("delegation-order-")) {
            runtime.delegation().issueOrder(
                    gw, operation.substring("delegation-order-".length()), id);
            return true;
        }
        if (!isStillValidForPlayer(operation, id, runtime, gw)) {
            player.sendSystemMessage(refusal("straja.npc.action_stale", "straja.remedy.retry"));
            return false;
        }
        switch (operation) {
            case "faq" -> PlayerLanguage.show(player, () -> performFaq(id, player, runtime, gw));
            case "more", "main" -> PlayerLanguage.show(player, () ->
                    showSurfacePage(player, runtime, gw, id, "main".equals(operation)));
            case "duty-checkpoint" -> runtime.guardDuty().checkpoint(gw, id);
            case "mission-join" -> runtime.missionRoleplay().join(gw, id);
            case "mission-accept" -> runtime.missionRoleplay().accept(gw, id);
            case "mission-decline" -> runtime.missionRoleplay().decline(gw, id);
            case "mission-invite" -> openMissionForm(player, runtime, gw,
                    com.dwurdy.straja.application.port.in.MissionRoleplayUseCase.Action.INVITE, id);
            case "v2-mission-claim" -> claimV2Mission(runtime, gw, id);
            case "mission-complete" -> runtime.missionRoleplay().complete(gw, id);
            case "mission-reward" -> runtime.missionRoleplay().claimReward(gw, id);
            case "mission-reward-recover" -> runtime.missionRoleplay().recoverReward(gw, id);
            case "mission-report" -> openMissionForm(player, runtime, gw,
                    com.dwurdy.straja.application.port.in.MissionRoleplayUseCase.Action.REPORT, id);
            case "mission-fail" -> openMissionForm(player, runtime, gw,
                    com.dwurdy.straja.application.port.in.MissionRoleplayUseCase.Action.FAIL, id);
            case "mission-template-issue" -> runtime.missionRoleplay().draftFromTemplate(gw, id);
            case "trades-enroll" -> openJoinRequestForm(player, runtime, gw, id);
            case "join-read" -> readJoinRequest(player, runtime, gw, id);
            case "join-review" -> openJoinReviewForm(player, runtime, gw, id);
            case "complaint-report" -> openComplaintForm(player, runtime, gw,
                    com.dwurdy.straja.application.port.in.ComplaintRoleplayUseCase.Action.REPORT, id);
            case "complaint-review" -> openComplaintForm(player, runtime, gw,
                    com.dwurdy.straja.application.port.in.ComplaintRoleplayUseCase.Action.REVIEW, id);
            case "complaint-withdraw" -> openComplaintForm(player, runtime, gw,
                    com.dwurdy.straja.application.port.in.ComplaintRoleplayUseCase.Action.WITHDRAW, id);
            case "custody-accept" -> runtime.custodyRoleplay().accept(gw, id);
            case "custody-refuse" -> runtime.custodyRoleplay().refuse(gw, id);
            case "frisk-accept" -> runtime.frisks().accept(gw, id);
            case "frisk-decline" -> runtime.frisks().decline(gw, id);
            case "board-take" -> runtime.missionBoard().take(gw, id);
            case "board-turn-in" -> runtime.missionBoard().turnIn(gw, id);
            case "board-remove" -> runtime.missionBoard().remove(gw, id);
            case "surrender" -> runtime.surrenders().surrender(gw);
            case "custody-release" -> runtime.custodyRoleplay().releaseById(gw, id);
            case "complaint-claim" -> runtime.complaintRoleplay().claim(gw, id);
            case "complaint-join" -> runtime.complaintRoleplay().join(gw, id);
            case "complaint-leave" -> runtime.complaintRoleplay().leave(gw, id);
            case "complaint-confirm" -> runtime.complaintRoleplay().confirm(gw, id);
            case "fine-pay" -> runtime.fineRoleplay().pay(gw, id);
            case "fine-refuse" -> runtime.fineRoleplay().refusePayment(gw, id);
            case "fine-appeal" -> openFineForm(player, runtime, gw,
                    com.dwurdy.straja.application.port.in.FineRoleplayUseCase.Action.APPEAL, id);
            case "fine-appeal-review" -> openFineForm(player, runtime, gw,
                    com.dwurdy.straja.application.port.in.FineRoleplayUseCase.Action.REVIEW_APPEAL, id);
            case "fine-task-accept" -> runtime.fineRoleplay().acceptTask(gw, id);
            case "fine-task-complete" -> runtime.fineRoleplay().completeTask(gw, id);
            case "fine-task-arrest" -> runtime.fineRoleplay().arrest(gw, id, null);
            case "fine-task-reward" -> runtime.fineRoleplay().claimTaskReward(gw, id);
            case "archive-folder-read" -> runtime.archiveRoleplay().readFolder(gw, id);
            case "archive-sheet-read" -> runtime.archiveRoleplay().readSheet(gw, id);
            case "archive-sheet-submit" -> runtime.archiveRoleplay().submitSheet(gw, id);
            case "archive-sheet-revoke" -> runtime.archiveRoleplay().revokeSheet(gw, id);
            case "archive-folder-issue" -> openArchiveForm(player, runtime, gw,
                    com.dwurdy.straja.application.port.in.ArchiveRoleplayUseCase.Action.ISSUE_FOLDER, id);
            case "archive-sheet-new" -> openArchiveForm(player, runtime, gw,
                    com.dwurdy.straja.application.port.in.ArchiveRoleplayUseCase.Action.NEW_SHEET, id);
            case "archive-sheet-edit" -> openArchiveForm(player, runtime, gw,
                    com.dwurdy.straja.application.port.in.ArchiveRoleplayUseCase.Action.EDIT_SHEET, id);
            case "archive-recipients" -> openArchiveForm(player, runtime, gw,
                    com.dwurdy.straja.application.port.in.ArchiveRoleplayUseCase.Action.SET_RECIPIENTS, id);
            case "archive-sheet-sign" -> openArchiveForm(player, runtime, gw,
                    com.dwurdy.straja.application.port.in.ArchiveRoleplayUseCase.Action.SIGN_SHEET, id);
            case "archive-sheet-copy" -> openArchiveForm(player, runtime, gw,
                    com.dwurdy.straja.application.port.in.ArchiveRoleplayUseCase.Action.COPY_SHEET, id);
            case "archive-sheet-envelope" -> openArchiveForm(player, runtime, gw,
                    com.dwurdy.straja.application.port.in.ArchiveRoleplayUseCase.Action.PACK_ENVELOPE, id);
            case "archive-sheet-issue" -> openArchiveForm(player, runtime, gw,
                    com.dwurdy.straja.application.port.in.ArchiveRoleplayUseCase.Action.ISSUE_DOCUMENT, id);
            case "report-review" -> openReportReviewForm(player, runtime, gw, id);
            case "petition-read" -> readPetition(player, runtime, gw, id);
            case "petition-review" -> openPetitionReviewForm(player, runtime, gw, id);
            case "audience-review" -> openAudienceReviewForm(player, runtime, gw, id);
            case "delegation-mode" -> runtime.delegation().cycleMode(gw, id);
            case "delegation-window" -> runtime.delegation().cycleTimeout(gw, id);
            case "delegation-revoke" -> runtime.delegation().revokeOrder(gw, id);
            // FUN-11 parole ops — the digest row finally lands somewhere real:
            // review opens the hearing page (desk) or the case summary (chat),
            // the officer verbs re-verify inside the service on every click.
            case "parole-review" -> paroleReview(player, runtime, gw, id);
            case "parole-open" -> runtime.parole().open(gw, id);
            case "parole-decide-paroled" -> runtime.parole().decide(gw, id, "PAROLED");
            case "parole-decide-denied" -> runtime.parole().decide(gw, id, "DENIED");
            case "parole-decide-conditional" -> runtime.parole().decide(gw, id, "CONDITIONAL");
            case "parole-object" -> runtime.parole().object(gw, id);
            case "parole-advocate-answer" -> runtime.parole()
                    .advocateAnswer(gw, "accept".equals(id));
            case "admin-dossier" -> runtime.adminRoleplay().dossier(gw, id);
            case "admin-promote" -> runtime.adminRoleplay().promote(gw, id);
            case "admin-demote" -> runtime.adminRoleplay().demote(gw, id);
            case "admin-suspend" -> runtime.adminRoleplay().suspend(gw, id);
            case "admin-fire" -> runtime.adminRoleplay().fire(gw, id);
            case "admin-reinstate" -> runtime.adminRoleplay().reinstate(gw, id);
            case "tool-npc-assign" -> {
                // recordId = "<entityUuid>-<role>"; entity UUIDs are fixed-width.
                String npcUuid = id.length() > 37 ? id.substring(0, 36) : "";
                String role = id.length() > 37 ? id.substring(37) : "";
                runtime.adminTools().npcAssign(gw, npcUuid, role);
                var npc = loadedNpc(player, npcUuid);
                if (npc != null) {
                    // Reflect the persisted record, not the raw token input —
                    // an unknown role must not reach the live entity.
                    var registration = runtime.npcRegistry().registration(npcUuid);
                    if (registration != null && registration.role() != null
                            && !registration.role().isEmpty()) {
                        npc.setRoleId(registration.role());
                    }
                }
            }
            case "tool-npc-rename" -> openToolForm(player, runtime, id, true);
            case "tool-npc-skin" -> openToolForm(player, runtime, id, false);
            case "tool-npc-remove" -> sendNpcRemoveConfirm(player, runtime, id);
            case "tool-npc-remove-confirm" -> {
                runtime.adminTools().npcRemove(gw, id);
                var npc = loadedNpc(player, id);
                if (npc != null) npc.discard();
            }
            case "tool-npc-record" -> runtime.adminTools().npcShowRecord(gw, id);
            case "tool-survey-stamp" -> runtime.adminTools().surveyStamp(gw, id);
            case "incident-accept" -> runtime.expansionRoleplay().acceptIncident(gw, id);
            case "dispatch-accept" -> runtime.dispatch().accept(gw, id);
            case "dispatch-decline" -> runtime.dispatch().decline(gw, id);
            case "incident-join" -> runtime.expansionRoleplay().joinIncident(gw, id);
            case "incident-leave" -> runtime.expansionRoleplay().leaveIncident(gw, id);
            case "incident-resolve" -> openIncidentResolveForm(player, runtime, id);
            case "bolo-cancel" -> runtime.expansionRoleplay().cancelBolo(gw, id);
            case "evidence-deposit" -> runtime.expansionRoleplay().depositEvidence(gw, id);
            case "evidence-return" -> runtime.expansionRoleplay().returnEvidence(gw, id);
            case "evidence-transfer" -> openEvidenceTransferForm(player, id);
            case "evidence-destroy" -> openEvidenceDestroyForm(player, id);
            case "armory-buy" -> runtime.armory().buy(gw, id);
            case "armory-reserve" -> runtime.armory().buyReserve(gw, id);
            // FUN-7/8 board rows — the officer verbs behind the live pages;
            // rank and record freshness re-verify inside each service.
            case "manhunt-calloff" -> runtime.manhunts().callOff(gw, id, "desk");
            case "transfer-join" -> runtime.transfers().join(gw, id);
            case "transfer-pickup" -> runtime.transfers().pickup(gw, id);
            case "transfer-cancel" -> runtime.transfers().cancel(gw, id);
            case "bounty-cancel" -> runtime.bounties().cancel(gw, id);
            default -> { return false; }
        }
        return true;
    }

    private static void performFaq(String target, Player player,
                                    com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                    com.dwurdy.straja.application.port.out.PlayerGateway gw) {
        var parsed = NpcFaqSurface.parseTarget(target);
        if (parsed.isEmpty()) {
            gw.refuse("straja.npc.faq_gone", "straja.remedy.retry");
            return;
        }
        var context = faqContext(runtime, gw);
        var targetRef = parsed.get();
        if (!NpcFaqSurface.targetAvailable(targetRef, context)) {
            gw.refuse("straja.npc.faq_branch_gone", "straja.remedy.faq");
            sendGuidance(player, NpcFaqSurface.root(targetRef.origin(), context));
            return;
        }
        switch (targetRef.kind()) {
            case "root" -> sendGuidance(player, NpcFaqSurface.root(targetRef.origin(), context));
            case "menu" -> sendGuidance(player,
                    NpcFaqSurface.menu(targetRef.origin(), context, targetRef.topic()));
            case "answer" -> {
                gw.tell("[FAQ] " + NpcFaqSurface.answer(
                        targetRef.origin(), targetRef.topic(), targetRef.question(), context));
                sendGuidance(player,
                        NpcFaqSurface.menu(targetRef.origin(), context, targetRef.topic()));
            }
            default -> gw.refuse("straja.npc.faq_unknown", "straja.remedy.fix_retry");
        }
    }

    /**
     * Shared player-state context for surface ordering and FAQ gating — the two
     * must classify a player identically, so both read this one source.
     */
    private static NpcFaqSurface.Context faqContext(
            com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
            com.dwurdy.straja.application.port.out.PlayerGateway gw) {
        var state = runtime.playerQueries().readState(gw);
        int rank = state == null ? com.dwurdy.straja.domain.model.Rank.CIVIL.level() : state.rank;
        var personnel = runtime.v2Personnel().find(gw.uuid().toString());
        String stationId = personnel == null || personnel.homeStationId == null
                || personnel.homeStationId.isBlank() ? "hq" : personnel.homeStationId;
        return NpcFaqSurface.Context.from(state, runtime.playerQueries().isCommissioner(gw),
                runtime.policies().rankName(rank), runtime.v2Stations().messageTemplates(stationId));
    }

    /** Re-renders a role surface page: the primary page for "main", the «Mai multe…» overflow for "more". */
    private static void showSurfacePage(Player player,
                                        com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                        com.dwurdy.straja.application.port.out.PlayerGateway gw,
                                        String roleKey, boolean primaryPage) {
        var route = NpcFaqSurface.roleForKey(roleKey);
        String roleId = NpcPlayerSurface.roleIdFor(route);
        if (route == NpcPlayerSurface.RoleRoute.UNKNOWN || roleId.isEmpty()) {
            gw.refuse("straja.npc.menu_gone", "straja.remedy.retry");
            return;
        }
        var ordered = NpcPlayerSurface.orderedFor(roleId, stateAwareActions(roleId, runtime, gw),
                faqContext(runtime, gw), action -> DisabledFeatures.hides(runtime.policies(), action));
        if (primaryPage || ordered.overflow().isEmpty()) {
            sendGuidance(player, ordered.surface());
            return;
        }
        player.sendSystemMessage(Component.translatable("straja.ui.more.header"));
        var actions = new ArrayList<>(ordered.overflow());
        actions.add(NpcPlayerSurface.backLink(roleKey));
        sendGuidance(player, new NpcPlayerSurface.RoleSurface(
                route, "", "", List.copyOf(actions)));
    }

    /** The loaded Straja NPC entity across all server levels, or null. */
    private static StrajaNpcEntity loadedNpc(Player player, String entityUuid) {
        try {
            var server = player.getServer();
            if (server == null) return null;
            var uuid = java.util.UUID.fromString(entityUuid);
            for (var lvl : server.getAllLevels()) {
                if (lvl.getEntity(uuid) instanceof StrajaNpcEntity npc) return npc;
            }
        } catch (IllegalArgumentException ignored) {}
        return null;
    }

    /** Wand text actions (rename / skin) run through the native form surface. */
    private static boolean openToolForm(Player player,
                                        com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                        String entityUuid, boolean name) {
        if (!runtime.adminTools().npcStillRegistered(entityUuid)) {
            player.sendSystemMessage(refusal("straja.npc.unregistered", "straja.remedy.faq"));
            return true;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) return true;
        FormSessionBridge.open(serverPlayer, new FormSessionUseCase.Request(
                name ? FormSessionUseCase.Action.TOOL_NPC_NAME
                        : FormSessionUseCase.Action.TOOL_NPC_SKIN,
                entityUuid,
                name ? Tr.t("Rename NPC") : Tr.t("New skin"),
                name ? Tr.t("The NPC's new display name.") : Tr.t("The skin ID for this NPC."),
                java.util.List.of(new FormSessionUseCase.Field(
                        name ? FormField.NAME : FormField.SKIN, name ? Tr.t("Name") : "Skin", 80, false))));
        return true;
    }

    /** Removal is destructive — the first click mints a second confirm token. */
    private static boolean sendNpcRemoveConfirm(Player player,
                                                com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                                String entityUuid) {
        if (!runtime.adminTools().npcStillRegistered(entityUuid)) {
            player.sendSystemMessage(refusal("straja.npc.unregistered", "straja.remedy.faq"));
            return true;
        }
        String token = NpcInteractionService.issueActionToken(player.getUUID(),
                "tool-npc-remove-confirm:" + entityUuid);
        // A bound foreign entity is never discarded — detach drops only the
        // registry record; a loaded StrajaNpcEntity is deleted with it.
        boolean nativeEntity = loadedNpc(player, entityUuid) != null;
        MutableComponent confirm = Component.literal(
                nativeEntity ? Tr.t("[Confirm removal]") : Tr.t("[Confirm detachment]")).withStyle(style -> style
                .withColor(ChatFormatting.RED)
                .withUnderlined(true)
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                        Component.literal(nativeEntity
                                ? Tr.t("This action is permanent.")
                                : Tr.t("The entity stays in the world; only its Straja role is withdrawn."))))
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                        "/straja npc-action " + token)));
        player.sendSystemMessage(Component.literal(nativeEntity
                ? Tr.t("%sThe removal is permanent. ", Text.STRAJA_PREFIX)
                : Tr.t("%sDetaching only withdraws the Straja role. ", Text.STRAJA_PREFIX)).append(confirm));
        return true;
    }

    /**
     * Renders an admin-tool menu as a desk chest-menu when menus are enabled —
     * each row dispatches {@code performAction} directly inside the open
     * container and {@code tool-npc-remove} passes through the in-GUI YES/NO
     * page. The clickable chat line stays the fallback for headless players
     * and {@code npcMenus.enabled=false}, each button still bound to a fresh
     * short-lived one-use token.
     */
    public static void sendToolMenu(ServerPlayer player,
                                    com.dwurdy.straja.application.port.in.AdminToolsUseCase.Menu menu) {
        if (player == null || menu == null) return;
        if (com.dwurdy.straja.adapter.in.menu.DeskMenuService.openToolMenu(player, menu)) return;
        MutableComponent message = Component.literal(menu.title());
        for (var action : menu.actions()) {
            message.append(Component.literal(" "))
                    .append(toolButton(player, Component.literal(action.label()), action.actionId()));
        }
        player.sendSystemMessage(message);
    }

    /** A single clickable row sent on its own line (e.g. the cell confirm). */
    public static void sendToolPrompt(ServerPlayer player, String text, String label, String actionId) {
        if (player == null) return;
        if (tryOpenToolPrompt(player, text, label, actionId)) return;
        player.sendSystemMessage(Component.literal(text).append(Component.literal(" "))
                .append(toolButton(player, Component.literal(label), actionId)));
    }

    /** Component variant — translatable text/labels resolve per client locale. */
    public static void sendToolPrompt(ServerPlayer player, Component text, Component label, String actionId) {
        if (player == null) return;
        if (tryOpenToolPrompt(player, text == null ? "" : text.getString(),
                label == null ? Tr.t("Action") : label.getString(), actionId)) return;
        player.sendSystemMessage(text.copy().append(Component.literal(" "))
                .append(toolButton(player, label, actionId)));
    }

    /**
     * Only {@code tool-*} prompts become a one-row desk list (cell confirm,
     * future tool prompts). Everything else — trades enrollment, dispatch
     * accept/decline, V2 mission offers — keeps its chat buttons: those
     * flows are role-surface actions, not admin-tool menus.
     */
    private static boolean tryOpenToolPrompt(ServerPlayer player, String text,
                                             String label, String actionId) {
        if (actionId == null || !actionId.startsWith("tool-")) return false;
        return com.dwurdy.straja.adapter.in.menu.DeskMenuService.openList(player, text,
                java.util.List.of(new com.dwurdy.straja.adapter.in.menu.DeskMenuService.ListItem(
                        label, actionId)));
    }

    private static MutableComponent toolButton(ServerPlayer player, Component label, String actionId) {
        String token = NpcInteractionService.issueToolActionToken(player.getUUID(), actionId);
        return Component.literal("[").append(label).append(Component.literal("]"))
                .withStyle(style -> style
                .withColor(ChatFormatting.AQUA)
                .withUnderlined(true)
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                        Component.literal(Tr.t("Click to run."))))
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                        "/straja npc-action " + token)));
    }

    private static boolean openIncidentForm(Player player,
                                            com.dwurdy.straja.bootstrap.StrajaRuntime runtime) {
        if (!(player instanceof ServerPlayer serverPlayer)) return true;
        FormSessionBridge.open(serverPlayer, new FormSessionUseCase.Request(
                FormSessionUseCase.Action.INCIDENT_REPORT, "",
                Tr.t("Incident report"), Tr.t("Describe briefly what happened and where."),
                java.util.List.of(
                        new FormSessionUseCase.Field(FormField.CATEGORY, Tr.t("Category"), 80, false),
                        new FormSessionUseCase.Field(FormField.DESCRIPTION, Tr.t("Description"),
                                runtime.policies().incidentMaxDescriptionLength, true))));
        return true;
    }

    private static boolean openIncidentResolveForm(Player player,
                                                   com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                                   String incidentId) {
        if (!(player instanceof ServerPlayer serverPlayer)) return true;
        FormSessionBridge.open(serverPlayer, new FormSessionUseCase.Request(
                FormSessionUseCase.Action.INCIDENT_RESOLVE, incidentId,
                Tr.t("Close incident"), Tr.t("Choose the outcome and note what happened."),
                java.util.List.of(
                        new FormSessionUseCase.Field(FormField.RESOLUTION,
                                Tr.t("Code (RESOLVED/TRANSFERRED/FALSE_REPORT/NO_ACTION)"), 32, false),
                        new FormSessionUseCase.Field(FormField.NOTES, Tr.t("Notes"),
                                runtime.policies().incidentMaxDescriptionLength, true))));
        return true;
    }

    private static boolean openBoloForm(Player player,
                                        com.dwurdy.straja.bootstrap.StrajaRuntime runtime) {
        if (!(player instanceof ServerPlayer serverPlayer)) return true;
        FormSessionBridge.open(serverPlayer, new FormSessionUseCase.Request(
                FormSessionUseCase.Action.BOLO_CREATE, "",
                Tr.t("Issue BOLO"), Tr.t("A BOLO is an information alert, not an arrest warrant."),
                java.util.List.of(
                        new FormSessionUseCase.Field(FormField.SUBJECT, Tr.t("Online player"), 64, false),
                        new FormSessionUseCase.Field(FormField.REASON, Tr.t("Reason"), runtime.policies().boloMaxReasonLength, true),
                        new FormSessionUseCase.Field(FormField.NOTES, Tr.t("Notes"), runtime.policies().incidentMaxDescriptionLength, true),
                        new FormSessionUseCase.Field(FormField.AUTHORITY, "INFORMATION_ONLY", 32, false),
                        new FormSessionUseCase.Field(FormField.INCIDENT_ID, Tr.t("Linked incident (optional)"), 80, false, false))));
        return true;
    }

    private static boolean openReputationViewForm(Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)) return true;
        FormSessionBridge.open(serverPlayer, new FormSessionUseCase.Request(
                FormSessionUseCase.Action.REPUTATION_VIEW, "",
                Tr.t("Reputation history"), Tr.t("Commissioner only; enter an online player."),
                java.util.List.of(new FormSessionUseCase.Field(
                        FormField.SUBJECT, Tr.t("Player"), 64, false))));
        return true;
    }

    private static boolean openReputationCorrectionForm(Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)) return true;
        FormSessionBridge.open(serverPlayer, new FormSessionUseCase.Request(
                FormSessionUseCase.Action.REPUTATION_CORRECTION, "",
                Tr.t("Reputation correction"), Tr.t("Only the Commissioner can change reputation; the reason is required."),
                java.util.List.of(
                        new FormSessionUseCase.Field(FormField.SUBJECT, Tr.t("Online player"), 64, false),
                        new FormSessionUseCase.Field(FormField.DELTA, Tr.t("Change"), 8, false),
                        new FormSessionUseCase.Field(FormField.REASON, Tr.t("Reason"), 240, true))));
        return true;
    }

    public static boolean openEvidenceForm(
            Player player,
            com.dwurdy.straja.application.port.in.RoleplayExpansionUseCase.SearchView search,
            com.dwurdy.straja.bootstrap.StrajaRuntime runtime) {
        if (!(player instanceof ServerPlayer serverPlayer) || search == null) return false;
        String slots = search.slots().stream()
                .map(entry -> entry.slot() + ": " + entry.item().id() + " x" + entry.item().count())
                .collect(java.util.stream.Collectors.joining("; "));
        FormSessionBridge.open(serverPlayer, new FormSessionUseCase.Request(
                FormSessionUseCase.Action.EVIDENCE_CONFISCATE, search.token(),
                Tr.t("Search: %s", search.targetName()),
                Tr.t("Available slots: %s", slots),
                java.util.List.of(
                        new FormSessionUseCase.Field(FormField.SLOT, Tr.t("Slot"), 3, false),
                        new FormSessionUseCase.Field(FormField.AMOUNT, Tr.t("Exact quantity"), 4, false),
                        new FormSessionUseCase.Field(FormField.REASON, Tr.t("Reason"),
                                runtime.policies().evidenceMaxReasonLength, true),
                        new FormSessionUseCase.Field(FormField.INCIDENT_ID,
                                Tr.t("Linked incident (optional)"), 80, false, false))));
        return true;
    }

    private static boolean openEvidenceTransferForm(Player player, String evidenceId) {
        if (!(player instanceof ServerPlayer serverPlayer)) return true;
        FormSessionBridge.open(serverPlayer, new FormSessionUseCase.Request(
                FormSessionUseCase.Action.EVIDENCE_TRANSFER, evidenceId,
                Tr.t("Transfer evidence %s", evidenceId),
                Tr.t("Enter the authorized online custodian and the reason for the transfer."),
                java.util.List.of(
                        new FormSessionUseCase.Field(FormField.CUSTODIAN, Tr.t("Custodian"), 64, false),
                        new FormSessionUseCase.Field(FormField.REASON, Tr.t("Reason"), 200, true))));
        return true;
    }

    private static boolean openEvidenceDestroyForm(Player player, String evidenceId) {
        if (!(player instanceof ServerPlayer serverPlayer)) return true;
        FormSessionBridge.open(serverPlayer, new FormSessionUseCase.Request(
                FormSessionUseCase.Action.EVIDENCE_DESTROY, evidenceId,
                Tr.t("Destroy evidence %s", evidenceId),
                Tr.t("This action is final and only the Commissioner can do it. The reason is required."),
                java.util.List.of(new FormSessionUseCase.Field(FormField.REASON, Tr.t("Reason"), 200, true))));
        return true;
    }

    private static boolean openEvidenceCaseViewForm(Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)) return true;
        FormSessionBridge.open(serverPlayer, new FormSessionUseCase.Request(
                FormSessionUseCase.Action.EVIDENCE_CASE_VIEW, "",
                Tr.t("Evidence on file"), Tr.t("Enter the arrest record ID."),
                java.util.List.of(new FormSessionUseCase.Field(FormField.CASE_ID, Tr.t("Record"), 80, false))));
        return true;
    }

    private static boolean openArrestHandoffForm(Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)) return true;
        FormSessionBridge.open(serverPlayer, new FormSessionUseCase.Request(
                FormSessionUseCase.Action.ARREST_HANDOFF, "",
                Tr.t("Hand over to the Jailer"), Tr.t("Complete the hand-over of an active sentence."),
                java.util.List.of(
                        new FormSessionUseCase.Field(FormField.DETAINEE, Tr.t("Online prisoner"), 64, false),
                        new FormSessionUseCase.Field(FormField.SENTENCE_ID, Tr.t("Sentence ID"), 80, false),
                        new FormSessionUseCase.Field(FormField.NOTES, Tr.t("Notes"), 240, true))));
        return true;
    }

    private static void tellIncidents(com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                      com.dwurdy.straja.application.port.out.PlayerGateway player) {
        var incidents = runtime.expansionRoleplay().activeIncidents(player);
        if (incidents.isEmpty()) {
            player.refuse("straja.npc.no_incidents", "straja.remedy.wait");
            return;
        }
        for (var incident : incidents) {
            player.tell(incident.id() + " [" + incident.priority() + "] "
                    + incident.title() + " — " + incident.location()
                    + " — " + incident.status());
        }
    }

    private static void tellRoster(com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                   com.dwurdy.straja.application.port.out.PlayerGateway player) {
        var roster = runtime.expansionRoleplay().dutyRoster(player);
        if (roster.isEmpty()) {
            player.refuse("straja.npc.roster_empty", "straja.remedy.duty");
            return;
        }
        for (var entry : roster) {
            player.tell(entry.callsign() + " — " + entry.name() + " — "
                    + entry.rank() + " — " + entry.operationalState());
        }
    }

    private static void tellBolos(com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                  com.dwurdy.straja.application.port.out.PlayerGateway player) {
        var bolos = runtime.expansionRoleplay().activeBolos(player);
        if (bolos.isEmpty()) {
            player.refuse("straja.npc.no_bolos", "straja.remedy.wait");
            return;
        }
        for (var bolo : bolos) {
            player.tell(bolo.id() + " — " + bolo.subject() + " — " + bolo.reason()
                    + " — " + bolo.authority()
                    + (bolo.arrestAuthority() ? Tr.t(" [authoritative task]") : Tr.t(" [INFORMATION]")));
        }
    }

    /** FUN-6: the dispatch board — open calls with click-to-answer buttons. */
    private static void tellDispatchBoard(com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                          com.dwurdy.straja.application.port.out.PlayerGateway gw,
                                          Player player) {
        // Members only — the board names live subjects and locations.
        if (runtime.playerQueries().rankPrefixFor(gw) == null) {
            gw.refuse("straja.incident.work_rank", "straja.remedy.recruiter");
            return;
        }
        var calls = runtime.dispatch().board();
        if (calls.isEmpty()) {
            gw.tell(Tr.t("The dispatch board is empty; all quiet out there."));
            return;
        }
        gw.tell(Tr.t("Dispatch: %s calls:", calls.size()));
        for (var call : calls) {
            boolean open = "OPEN".equals(call.status);
            gw.tell("  " + call.id + " [" + call.severity + "] " + call.title
                    + " — " + (open ? Tr.t("open (%s)", call.band) : Tr.t("taken by %s",
                            call.acceptedByName))
                    + (call.subjectName.isBlank() ? "" : " — " + call.subjectName));
            if (open && player instanceof ServerPlayer serverPlayer) {
                sendToolPrompt(serverPlayer, "", Tr.t("Take %s", call.id),
                        "dispatch-accept:" + call.id);
                sendToolPrompt(serverPlayer, "", Tr.t("Refuse %s", call.id),
                        "dispatch-decline:" + call.id);
            }
        }
    }

    private static void tellDelegationLedger(com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                             com.dwurdy.straja.application.port.out.PlayerGateway player) {
        var decisions = runtime.delegation().recentDecisions(player, 12);
        if (decisions.isEmpty()) {
            player.refuse("straja.delegation.ledger_empty", "straja.remedy.wait");
            return;
        }
        player.tell(Tr.t("Log of delegated decisions:"));
        for (var decision : decisions) {
            player.tell("• " + decision.action + " " + decision.requestId + " → "
                    + decision.outcome
                    + (decision.orderId == null || decision.orderId.isBlank()
                            ? "" : " (" + decision.orderId + ")")
                    + (decision.presumed ? Tr.t(" [presumed]") : "")
                    + " — " + decision.authorityName);
        }
    }

    private static void tellReputation(com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                       com.dwurdy.straja.application.port.out.PlayerGateway player) {
        var view = runtime.expansionRoleplay().reputation(player, player);
        if (view == null) return;
        player.tell(Tr.t("Your reputation: %s: %s. Reputation is not authority to arrest.", view.score(),
                view.band()));
    }

    private static void tellArrestRecord(com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                         com.dwurdy.straja.application.port.out.PlayerGateway player) {
        var records = runtime.arrestRecords().recordsForDetainee(player);
        if (records.isEmpty()) {
            player.refuse("straja.npc.no_arrest_case", "straja.remedy.faq");
            return;
        }
        for (var record : records) {
            player.tell(Tr.t("%s [%s] reason: %s; sentence %s days", record.id, record.status,
                    record.detentionReason, record.sentenceDays));
        }
    }

    private static void tellArrestRecords(com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                          com.dwurdy.straja.application.port.out.PlayerGateway player) {
        var records = runtime.arrestRecords().recordsFor(player);
        if (records.isEmpty()) {
            player.refuse("straja.npc.no_arrest_cases", "straja.remedy.faq");
            return;
        }
        for (var record : records) {
            player.tell(Tr.t("%s [%s] %s | reason: %s | evidence: %s", record.id, record.status,
                    record.detaineeName, record.detentionReason, String.join(", ", record.evidenceIds)));
        }
    }

    private static void tellEvidence(com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                     com.dwurdy.straja.application.port.out.PlayerGateway player) {
        var records = runtime.evidence().recordsFor(player);
        if (records.isEmpty()) {
            player.refuse("straja.npc.no_evidence", "straja.remedy.archivist");
            return;
        }
        for (var record : records) {
            player.tell(record.id + " — " + record.itemId + " x" + record.amount
                    + " — " + record.status + " — " + record.currentLocation
                    + (record.caseId == null || record.caseId.isBlank() ? "" : Tr.t(", record %s",
                            record.caseId)));
            if (record.custodyHistory != null) {
                for (var event : record.custodyHistory) {
                    player.tell(Tr.t("  chain: %s → %s / %s / %s", event.previousStatus, event.newStatus,
                            event.reason, event.actorName));
                }
            }
        }
    }

    private static boolean openQuizForm(Player player, ServerLevel level,
                                        com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                        com.dwurdy.straja.application.port.out.PlayerGateway gw) {
        if (!(player instanceof ServerPlayer serverPlayer)) return true;
        var prompt = runtime.guardRecruitment().currentQuizPrompt(gw);
        if (prompt.isEmpty()) return true;
        com.dwurdy.straja.adapter.in.form.FormSubmissionRouter.openQuiz(serverPlayer, prompt.get());
        return true;
    }

    private static boolean openFactionForm(Player player,
                                           com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                           com.dwurdy.straja.application.port.out.PlayerGateway gw) {
        if (!(player instanceof ServerPlayer serverPlayer)) return true;
        int maxLength = runtime.guardRecruitment().nativeFactionMaxLength();
        FormSessionBridge.open(serverPlayer, new FormSessionUseCase.Request(
                FormSessionUseCase.Action.FACTION_DECLARE, "",
                Tr.t("Native faction"), Tr.t("Declare the faction you come from. During a shift you act as a Guard of the Castle. "
                        + "Write \"none\" to clear it."),
                java.util.List.of(new FormSessionUseCase.Field(
                        FormField.FACTION, Tr.t("Faction"), maxLength, false))));
        return true;
    }

    private static boolean openMissionForm(Player player,
                                           com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                           com.dwurdy.straja.application.port.out.PlayerGateway gw,
                                           com.dwurdy.straja.application.port.in.MissionRoleplayUseCase.Action required,
                                           String recordId) {
        String expected = recordId == null ? "" : recordId;
        boolean stillAvailable = runtime.missionRoleplay().availableActions(gw).stream()
                .anyMatch(a -> a.action() == required && expected.equals(a.missionId()));
        if (!stillAvailable) {
            player.sendSystemMessage(refusal("straja.npc.action_stale_mission", "straja.remedy.retry"));
            return true;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) return true;
        FormSessionUseCase.Request request = switch (required) {
            case REPORT -> new FormSessionUseCase.Request(
                    FormSessionUseCase.Action.MISSION_REPORT, expected,
                    Tr.t("Mission report"), Tr.t("Describe the outcome of the mission."),
                    java.util.List.of(new FormSessionUseCase.Field(FormField.REPORT, Tr.t("Report"), 2000, true)));
            case FAIL -> new FormSessionUseCase.Request(
                    FormSessionUseCase.Action.MISSION_FAIL, expected,
                    Tr.t("Voluntary end"), Tr.t("Explain why you are giving up."),
                    java.util.List.of(new FormSessionUseCase.Field(FormField.REASON, Tr.t("Reason"), 240, true)));
            case DRAFT_WRITE -> new FormSessionUseCase.Request(
                    FormSessionUseCase.Action.MISSION_DRAFT_WRITE, "",
                    Tr.t("New order"), Tr.t("Fill in the mission order."),
                    java.util.List.of(
                            new FormSessionUseCase.Field(FormField.MINUTES, Tr.t("Time (minutes)"), 5, false),
                            new FormSessionUseCase.Field(FormField.START, Tr.t("Start"), 16, false),
                            new FormSessionUseCase.Field(FormField.REWARD, Tr.t("Reward"), 10, false),
                            new FormSessionUseCase.Field(FormField.XP, Tr.t("Service points (empty = automatic)"), 7, false, false),
                            new FormSessionUseCase.Field(FormField.OBJECTIVE, Tr.t("Objective"), 2000, true)));
            case DRAFT_SCOPE -> new FormSessionUseCase.Request(
                    FormSessionUseCase.Action.MISSION_DRAFT_SCOPE, "",
                    Tr.t("Order participants"), Tr.t("Set the minimum rank, the maximum number and how people join."),
                    java.util.List.of(
                            new FormSessionUseCase.Field(FormField.MINIMUM_RANK, Tr.t("Minimum rank"), 16, false),
                            new FormSessionUseCase.Field(FormField.MAX_ASSIGNEES, Tr.t("Max participants"), 3, false),
                            new FormSessionUseCase.Field(FormField.OPEN, Tr.t("Open to all (yes/no)"), 5, false, false)));
            case ADJUST_BUDGET -> new FormSessionUseCase.Request(
                    FormSessionUseCase.Action.MISSION_BUDGET_ADJUST, "",
                    Tr.t("Budget adjustment"), Tr.t("Estimated hours and risk recalculate the reward. Fill in “Reward” only for a "
                            + "justified overrun; above the allowed margin the reason is required and gets "
                            + "recorded."),
                    java.util.List.of(
                            new FormSessionUseCase.Field(FormField.HOURS, Tr.t("Estimated hours"), 6, false),
                            new FormSessionUseCase.Field(FormField.RISK, Tr.t("Risk (multiplier)"), 6, false),
                            new FormSessionUseCase.Field(FormField.REWARD, Tr.t("Reward (empty = calculated)"), 10, false, false),
                            new FormSessionUseCase.Field(FormField.REASON, Tr.t("Reason for overrun"), 240, false, false)));
            case INVITE -> new FormSessionUseCase.Request(
                    FormSessionUseCase.Action.MISSION_INVITE, expected,
                    Tr.t("Assign participant"), Tr.t("Name of the player assigned to this order; they can accept or decline."),
                    java.util.List.of(
                            new FormSessionUseCase.Field(FormField.SUBJECT, Tr.t("Player"), 64, false)));
            default -> null;
        };
        if (request == null) return true;
        FormSessionBridge.open(serverPlayer, request);
        return true;
    }

    private static boolean openComplaintForm(Player player,
                                             com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                             com.dwurdy.straja.application.port.out.PlayerGateway gw,
                                             com.dwurdy.straja.application.port.in.ComplaintRoleplayUseCase.Action required,
                                             String recordId) {
        String expected = recordId == null ? "" : recordId;
        boolean stillAvailable = runtime.complaintRoleplay().availableActions(gw).stream()
                .anyMatch(a -> a.action() == required && expected.equals(a.complaintId()));
        if (!stillAvailable) {
            player.sendSystemMessage(refusal("straja.npc.action_stale_dossier", "straja.remedy.retry"));
            return true;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) return true;
        var limits = runtime.complaintRoleplay().limits();
        FormSessionUseCase.Request request = switch (required) {
            case SUBMIT -> new FormSessionUseCase.Request(
                    FormSessionUseCase.Action.COMPLAINT_SUBMIT, "",
                    Tr.t("New complaint"), Tr.t("Fill in the details of the complaint."),
                    java.util.List.of(
                            new FormSessionUseCase.Field(FormField.ACCUSED, Tr.t("Accused"), 80, false),
                            new FormSessionUseCase.Field(FormField.CATEGORY, Tr.t("Category"), 80, false),
                            new FormSessionUseCase.Field(FormField.DESCRIPTION, Tr.t("Description"),
                                    limits.description(), true)));
            case REPORT -> new FormSessionUseCase.Request(
                    FormSessionUseCase.Action.COMPLAINT_REPORT, expected,
                    Tr.t("Investigation report"), Tr.t("Describe the findings of the case."),
                    java.util.List.of(new FormSessionUseCase.Field(FormField.REPORT, Tr.t("Report"),
                            limits.evidence(), true)));
            case WITHDRAW -> new FormSessionUseCase.Request(
                    FormSessionUseCase.Action.COMPLAINT_WITHDRAW, expected,
                    Tr.t("Withdraw complaint"), Tr.t("Explain why you are withdrawing it."),
                    java.util.List.of(new FormSessionUseCase.Field(FormField.REASON, Tr.t("Reason"),
                            limits.withdrawalReason(), true)));
            case REVIEW -> new FormSessionUseCase.Request(
                    FormSessionUseCase.Action.COMPLAINT_REVIEW, expected,
                    Tr.t("Case review"), Tr.t("Choose approve, return or dismiss, and the reward."),
                    java.util.List.of(
                            FormSessionUseCase.fieldOf(com.dwurdy.straja.domain.model.ReviewForm.DECISION_COMPLAINT, false),
                            FormSessionUseCase.fieldOf(com.dwurdy.straja.domain.model.ReviewForm.REWARD, false)));
            default -> null;
        };
        if (request == null) return true;
        FormSessionBridge.open(serverPlayer, request);
        return true;
    }

    private static boolean openFineForm(Player player,
                                        com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                        com.dwurdy.straja.application.port.out.PlayerGateway gw,
                                        com.dwurdy.straja.application.port.in.FineRoleplayUseCase.Action required,
                                        String recordId) {
        String expected = recordId == null ? "" : recordId;
        boolean stillAvailable = runtime.fineRoleplay().availableActions(gw).stream()
                .anyMatch(a -> a.action() == required && expected.equals(a.recordId()));
        if (!stillAvailable) {
            player.sendSystemMessage(refusal("straja.npc.action_stale_fine", "straja.remedy.retry"));
            return true;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) return true;
        var limits = runtime.fineRoleplay().limits();
        FormSessionUseCase.Request request = switch (required) {
            case DRAFT_WRITE -> new FormSessionUseCase.Request(
                    FormSessionUseCase.Action.FINE_DRAFT, "",
                    Tr.t("New fine"), Tr.t("Fill in the details of the fine."),
                    java.util.List.of(
                            new FormSessionUseCase.Field(FormField.TARGET, Tr.t("Citizen"), 80, false),
                            new FormSessionUseCase.Field(FormField.AMOUNT, Tr.t("Amount"), 10, false),
                            new FormSessionUseCase.Field(FormField.LAW, Tr.t("Law"), limits.law(), false),
                            new FormSessionUseCase.Field(FormField.DESCRIPTION, Tr.t("Description"),
                                    limits.description(), true)));
            case APPEAL -> new FormSessionUseCase.Request(
                    FormSessionUseCase.Action.FINE_APPEAL, expected,
                    Tr.t("Appeal"), Tr.t("Explain why you are contesting it."),
                    java.util.List.of(new FormSessionUseCase.Field(FormField.REASON, Tr.t("Reason"),
                            limits.appealReason(), true)));
            case REVIEW_APPEAL -> new FormSessionUseCase.Request(
                    FormSessionUseCase.Action.FINE_APPEAL_REVIEW, expected,
                    Tr.t("Appeal decision"), Tr.t("Choose uphold, reduce or void."),
                    java.util.List.of(
                            FormSessionUseCase.fieldOf(com.dwurdy.straja.domain.model.ReviewForm.DECISION_APPEAL, false),
                            FormSessionUseCase.fieldOf(com.dwurdy.straja.domain.model.ReviewForm.REDUCED_AMOUNT, false),
                            new FormSessionUseCase.Field(FormField.REASON, Tr.t("Reason"),
                                    limits.reviewReason(), true)));
            case HEARING_WARRANT -> new FormSessionUseCase.Request(
                    FormSessionUseCase.Action.FINE_WARRANT, "",
                    Tr.t("Hearing warrant"), Tr.t("Fill in the target and the details of the warrant."),
                    java.util.List.of(
                            new FormSessionUseCase.Field(FormField.TARGET, Tr.t("Target"), 80, false),
                            new FormSessionUseCase.Field(FormField.DETAILS, Tr.t("Details"),
                                    limits.warrantReason(), true)));
            default -> null;
        };
        if (request == null) return true;
        FormSessionBridge.open(serverPlayer, request);
        return true;
    }

    private static boolean openReportSubmitForm(Player player,
                                                com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                                com.dwurdy.straja.application.port.out.PlayerGateway gw) {
        boolean stillAvailable = runtime.reportRoleplay().availableActions(gw).stream()
                .anyMatch(a -> a.action()
                        == com.dwurdy.straja.application.port.in.ReportUseCase.Action.SUBMIT);
        if (!stillAvailable) {
            player.sendSystemMessage(refusal("straja.npc.reports_members_only", "straja.remedy.reception"));
            return true;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) return true;
        // FUN-4: the institution drafts the report from its ledgers; the
        // member reviews the prefilled fields, adds a note, and signs.
        var draft = runtime.reportRoleplay().draft(gw);
        String activity = draft == null ? "" : draft.activity();
        String missions = draft == null ? "" : draft.missions();
        String incidents = draft == null ? "" : draft.incidents();
        FormSessionBridge.open(serverPlayer, new FormSessionUseCase.Request(
                FormSessionUseCase.Action.REPORT_SUBMIT, "",
                Tr.t("Activity report"),
                Tr.t("This report was drawn up from the activity register. Check it and sign."),
                java.util.List.of(
                        new FormSessionUseCase.Field(FormField.ACTIVITY, Tr.t("Activity"),
                                2000, true, true, activity),
                        new FormSessionUseCase.Field(FormField.MISSIONS, Tr.t("Missions"),
                                2000, true, true, missions),
                        new FormSessionUseCase.Field(FormField.INCIDENTS, Tr.t("Incidents"),
                                2000, true, true, incidents),
                        new FormSessionUseCase.Field(FormField.NOTES, Tr.t("Notes for the Commissioner"),
                                1000, true, false))));
        return true;
    }

    private static boolean openAudienceRequestForm(Player player,
                                                   com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                                   com.dwurdy.straja.application.port.out.PlayerGateway gw) {
        boolean stillAvailable = runtime.audienceRoleplay().availableActions(gw).stream()
                .anyMatch(a -> a.action()
                        == com.dwurdy.straja.application.port.in.AudienceUseCase.Action.REQUEST);
        if (!stillAvailable) {
            player.sendSystemMessage(refusal("straja.npc.audience_members_only", "straja.remedy.reception"));
            return true;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) return true;
        FormSessionBridge.open(serverPlayer, new FormSessionUseCase.Request(
                FormSessionUseCase.Action.AUDIENCE_REQUEST, "",
                Tr.t("Audience request"), Tr.t("Write why you want an audience with the Commissioner."),
                java.util.List.of(new FormSessionUseCase.Field(
                        FormField.REASON, Tr.t("Reason"),
                        com.dwurdy.straja.domain.model.Text.REASON_LIMIT, true))));
        return true;
    }

    private static boolean openAudienceReviewForm(Player player,
                                                  com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                                  com.dwurdy.straja.application.port.out.PlayerGateway gw,
                                                  String recordId) {
        if (!(player instanceof ServerPlayer serverPlayer)) return true;
        FormSessionBridge.open(serverPlayer, new FormSessionUseCase.Request(
                FormSessionUseCase.Action.AUDIENCE_REVIEW, recordId,
                Tr.t("Decide request %s", recordId), Tr.t("Decision: resolve or dismiss (note optional)."),
                java.util.List.of(
                        FormSessionUseCase.fieldOf(com.dwurdy.straja.domain.model.ReviewForm.DECISION_AUDIENCE, false),
                        FormSessionUseCase.fieldOf(com.dwurdy.straja.domain.model.ReviewForm.NOTE, true))));
        return true;
    }

    private static boolean openPetitionRequestForm(Player player,
                                                   com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                                   com.dwurdy.straja.application.port.out.PlayerGateway gw) {
        var target = runtime.guardRecruitment().petitionTarget(gw).orElse(null);
        if (target == null) {
            player.sendSystemMessage(refusal("straja.duty.promotion_state", "straja.remedy.ask_commissioner"));
            return true;
        }
        // Fail fast on the XP gate instead of letting the member fill the
        // form and get refused at submit.
        int requiredBlocks = runtime.v2Promotions().requiredBlocks(target);
        if (requiredBlocks > 0
                && !runtime.v2Promotions().petitionXpSatisfied(gw.uuid().toString(), target)) {
            player.sendSystemMessage(refusal("straja.duty.promotion_xp",
                    "straja.remedy.earn_blocks",
                    runtime.guardRecruitment().trainingView(gw).serviceBlocks() + "/" + requiredBlocks));
            return true;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) return true;
        FormSessionBridge.open(serverPlayer, new FormSessionUseCase.Request(
                FormSessionUseCase.Action.PETITION_REQUEST, "",
                Tr.t("Promotion request"), Tr.t("Write why you want the promotion to %s (optional).", runtime.policies().rankName(target)),
                java.util.List.of(new FormSessionUseCase.Field(
                        FormField.REASON, Tr.t("Reason"),
                        com.dwurdy.straja.domain.model.Text.REASON_LIMIT, true, false))));
        return true;
    }

    // ------------------------------------------------------------ parole forms

    /**
     * The filing form: re-checks the same gates {@code file()} applies so a
     * stale desk row gets the service's own refusal, then opens the native
     * reason form. recordId carries PAROLE | APPEAL into the submission.
     */
    private static boolean openParoleFileForm(Player player,
                                              com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                              com.dwurdy.straja.application.port.out.PlayerGateway gw,
                                              String kind) {
        var surface = runtime.parole().surface(
                gw.uuid() == null ? "" : gw.uuid().toString());
        if (!surface.prisoner() || !surface.eligible()
                || !surface.pendingId().isEmpty() || !surface.conditionalId().isEmpty()) {
            player.sendSystemMessage(refusal("straja.npc.action_stale", "straja.remedy.retry"));
            return true;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) return true;
        boolean appeal = "APPEAL".equals(kind);
        FormSessionBridge.open(serverPlayer, new FormSessionUseCase.Request(
                FormSessionUseCase.Action.PAROLE_FILE,
                appeal ? "APPEAL" : "PAROLE",
                appeal ? Tr.t("Appeal") : Tr.t("Release request"),
                appeal ? Tr.t("Write the grounds of your appeal (optional).")
                        : Tr.t("Write the grounds of your request (optional)."),
                java.util.List.of(new FormSessionUseCase.Field(
                        FormField.REASON, Tr.t("Reason"),
                        com.dwurdy.straja.domain.model.Text.REASON_LIMIT, true, false))));
        return true;
    }

    /** The advocate designation form — one name field, pending-case gated. */
    private static boolean openParoleAdvocateForm(Player player,
                                                  com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                                  com.dwurdy.straja.application.port.out.PlayerGateway gw) {
        var surface = runtime.parole().surface(
                gw.uuid() == null ? "" : gw.uuid().toString());
        if (surface.pendingId().isEmpty() || "AGREED".equals(surface.advocateStatus())) {
            player.sendSystemMessage(refusal("straja.npc.action_stale", "straja.remedy.retry"));
            return true;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) return true;
        FormSessionBridge.open(serverPlayer, new FormSessionUseCase.Request(
                FormSessionUseCase.Action.PAROLE_ADVOCATE, "",
                Tr.t("Advocate"), Tr.t("Name of the player who speaks for you."),
                java.util.List.of(new FormSessionUseCase.Field(
                        FormField.NAME, Tr.t("Player"), 40, false))));
        return true;
    }

    // ------------------------------------------------------------ detention loop forms

    /**
     * Live-board openers — a real client lands on the desk page (its own
     * revalidation at dispatch covers a stale click); everywhere else the
     * service's chat dump prints, matching the typed command byte-for-byte.
     */
    private static void manhuntBoard(Player player,
                                     com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                     com.dwurdy.straja.application.port.out.PlayerGateway gw) {
        if (player instanceof ServerPlayer serverPlayer
                && com.dwurdy.straja.adapter.in.menu.DeskMenuService.openDynamic(
                        serverPlayer,
                        com.dwurdy.straja.adapter.in.menu.DeskDynamicPages.MANHUNT, "")) {
            return;
        }
        runtime.manhunts().board(gw);
    }

    private static void transferBoard(Player player,
                                      com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                      com.dwurdy.straja.application.port.out.PlayerGateway gw) {
        if (player instanceof ServerPlayer serverPlayer
                && com.dwurdy.straja.adapter.in.menu.DeskMenuService.openDynamic(
                        serverPlayer,
                        com.dwurdy.straja.adapter.in.menu.DeskDynamicPages.TRANSFER, "")) {
            return;
        }
        runtime.transfers().listFor(gw);
    }

    private static void bountyBoard(Player player,
                                    com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                    com.dwurdy.straja.application.port.out.PlayerGateway gw) {
        if (player instanceof ServerPlayer serverPlayer
                && com.dwurdy.straja.adapter.in.menu.DeskMenuService.openDynamic(
                        serverPlayer,
                        com.dwurdy.straja.adapter.in.menu.DeskDynamicPages.BOUNTY, "")) {
            return;
        }
        runtime.bounties().list(gw);
    }

    /** Trade offer — the buyer's name and the labor-credit price (0 = favor). */
    private static boolean openTradeOfferForm(Player player,
                                              com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                              com.dwurdy.straja.application.port.out.PlayerGateway gw) {
        if (!(player instanceof ServerPlayer serverPlayer)) return true;
        FormSessionBridge.open(serverPlayer, new FormSessionUseCase.Request(
                FormSessionUseCase.Action.TRADE_OFFER, "",
                Tr.t("Offer a trade"),
                Tr.t("The buying prisoner and the price in work credits (0 = a favor, an IOU is issued)."),
                java.util.List.of(
                        new FormSessionUseCase.Field(FormField.TARGET, Tr.t("Prisoner"), 40, false),
                        new FormSessionUseCase.Field(FormField.AMOUNT, Tr.t("Price"), 10, false))));
        return true;
    }

    /** IOU — the creditor's name and the favor's text. */
    private static boolean openIouForm(Player player,
                                       com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                       com.dwurdy.straja.application.port.out.PlayerGateway gw) {
        if (!(player instanceof ServerPlayer serverPlayer)) return true;
        FormSessionBridge.open(serverPlayer, new FormSessionUseCase.Request(
                FormSessionUseCase.Action.IOU_ISSUE, "",
                Tr.t("Sign an IOU"),
                Tr.t("The creditor and the text of the favor; the note is handed over physically."),
                java.util.List.of(
                        new FormSessionUseCase.Field(FormField.TARGET, Tr.t("Creditor"), 40, false),
                        new FormSessionUseCase.Field(FormField.REASON, Tr.t("Favor"),
                                com.dwurdy.straja.domain.model.Text.REASON_LIMIT, true, false))));
        return true;
    }

    /** Third-party bail — the prisoner's name and an optional amount (blank = full). */
    private static boolean openBailForm(Player player,
                                        com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                        com.dwurdy.straja.application.port.out.PlayerGateway gw) {
        if (!(player instanceof ServerPlayer serverPlayer)) return true;
        FormSessionBridge.open(serverPlayer, new FormSessionUseCase.Request(
                FormSessionUseCase.Action.BAIL_PAY, "",
                Tr.t("Pay bail"),
                Tr.t("The prisoner's name and the amount; empty covers the whole remaining debt."),
                java.util.List.of(
                        new FormSessionUseCase.Field(FormField.TARGET, Tr.t("Prisoner"), 40, false),
                        new FormSessionUseCase.Field(FormField.AMOUNT, Tr.t("Amount"), 10, false, false))));
        return true;
    }

    /** Bounty posting — target, amount and an optional reason for the BOLO. */
    private static boolean openBountyForm(Player player,
                                          com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                          com.dwurdy.straja.application.port.out.PlayerGateway gw) {
        if (!(player instanceof ServerPlayer serverPlayer)) return true;
        FormSessionBridge.open(serverPlayer, new FormSessionUseCase.Request(
                FormSessionUseCase.Action.BOUNTY_POST, "",
                Tr.t("Post a bounty"),
                Tr.t("The target (online player), the amount and the reason; a BOLO is issued automatically."),
                java.util.List.of(
                        new FormSessionUseCase.Field(FormField.TARGET, Tr.t("Target"), 40, false),
                        new FormSessionUseCase.Field(FormField.AMOUNT, Tr.t("Amount"), 10, false),
                        new FormSessionUseCase.Field(FormField.REASON, Tr.t("Reason"),
                                com.dwurdy.straja.domain.model.Text.REASON_LIMIT, false, false))));
        return true;
    }

    /** Officer inspection — the traveler's name; rank re-verifies at consume. */
    private static boolean openInspectForm(Player player,
                                           com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                           com.dwurdy.straja.application.port.out.PlayerGateway gw) {
        if (!(player instanceof ServerPlayer serverPlayer)) return true;
        FormSessionBridge.open(serverPlayer, new FormSessionUseCase.Request(
                FormSessionUseCase.Action.INSPECT_PLAYER, "",
                Tr.t("Check documents"),
                Tr.t("Name of the player whose documents you check."),
                java.util.List.of(
                        new FormSessionUseCase.Field(FormField.TARGET, Tr.t("Player"), 40, false))));
        return true;
    }

    /** Announced absence — days away plus an optional reason for Comandament. */
    private static boolean openAbsenceForm(Player player,
                                           com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                           com.dwurdy.straja.application.port.out.PlayerGateway gw) {
        if (!(player instanceof ServerPlayer serverPlayer)) return true;
        FormSessionBridge.open(serverPlayer, new FormSessionUseCase.Request(
                FormSessionUseCase.Action.ABSENCE_DECLARE, "",
                Tr.t("Announce an absence"),
                Tr.t("How many days you will be away and why (optional); Command can see it."),
                java.util.List.of(
                        new FormSessionUseCase.Field(FormField.DAYS, Tr.t("Days"), 4, false),
                        new FormSessionUseCase.Field(FormField.REASON, Tr.t("Reason"),
                                com.dwurdy.straja.domain.model.Text.REASON_LIMIT, true, false))));
        return true;
    }

    /**
     * The digest/docket row: on a real client the hearing opens as a desk
     * page (a fresh session rooted at the case); elsewhere the case summary
     * prints so the click never lands on nothing.
     */
    private static void paroleReview(Player player,
                                     com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                     com.dwurdy.straja.application.port.out.PlayerGateway gw,
                                     String id) {
        var hearing = runtime.parole().findHearing(id);
        if (hearing == null) {
            player.sendSystemMessage(refusal("straja.npc.action_stale", "straja.remedy.retry"));
            return;
        }
        if (player instanceof ServerPlayer serverPlayer
                && com.dwurdy.straja.adapter.in.menu.DeskMenuService.openDynamic(
                        serverPlayer,
                        com.dwurdy.straja.adapter.in.menu.DeskDynamicPages.PAROLE_HEARING, id)) {
            return;
        }
        gw.tell(Tr.t("File %s · %s · %s · %s", hearing.id, hearing.kind, hearing.prisonerName,
                hearing.status));
    }

    /** Hands the reviewer a written book with the petition text + advisory stats. */
    private static boolean readPetition(Player player,
                                        com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                        com.dwurdy.straja.application.port.out.PlayerGateway gw,
                                        String recordId) {
        var application = runtime.v2Promotions().find(recordId);
        if (application == null || application.status
                != com.dwurdy.straja.domain.model.PromotionStatus.READY_FOR_APPROVAL) {
            player.sendSystemMessage(refusal("straja.petition.gone", "straja.remedy.retry"));
            return true;
        }
        if (!petitionReviewer(gw, runtime, application.targetGrade)) {
            player.sendSystemMessage(refusal("straja.audience.decide_commissioner", "straja.remedy.ask_commissioner"));
            return true;
        }
        String advisory = "";
        try {
            var subjectState = runtime.playerQueries().readState(
                    java.util.UUID.fromString(application.subjectUuid));
            advisory = Tr.t("Duty blocks: %s\nCurrent rank: %s", subjectState.serviceBlocks,
                    runtime.policies().rankName(subjectState.rank));
        } catch (IllegalArgumentException ignored) {}
        String subjectName = runtime.playerQueries().displayName(application.subjectUuid);
        java.util.List<String> pages = new java.util.ArrayList<>(java.util.List.of(
                Tr.t("Promotion request\n\nID: %s\nApplicant: %s\nFrom: %s\nTo: %s",
                        application.applicationId, subjectName,
                        runtime.policies().rankName(application.fromGrade),
                        runtime.policies().rankName(application.targetGrade)),
                Tr.t("Applicant's reason:\n\n%s", (application.petitionReason.isBlank()
                                ? Tr.t("(no written reason)") : application.petitionReason))));
        if (!advisory.isBlank()) {
            pages.add(Tr.t("Duty figures (for guidance):\n\n%s", advisory));
        }
        gw.giveWrittenBook(Tr.t("Request %s", application.applicationId),
                Tr.t("Straja Secretary"), pages);
        return true;
    }

    private static boolean openPetitionReviewForm(Player player,
                                                  com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                                  com.dwurdy.straja.application.port.out.PlayerGateway gw,
                                                  String recordId) {
        var application = runtime.v2Promotions().find(recordId);
        if (application == null || application.status
                != com.dwurdy.straja.domain.model.PromotionStatus.READY_FOR_APPROVAL) {
            player.sendSystemMessage(refusal("straja.petition.gone", "straja.remedy.retry"));
            return true;
        }
        if (!petitionReviewer(gw, runtime, application.targetGrade)) {
            player.sendSystemMessage(refusal("straja.audience.decide_commissioner", "straja.remedy.ask_commissioner"));
            return true;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) return true;
        // The request text travels in the same click: book first, then the
        // decision form. The record id carries the opened version so a
        // reason edited meanwhile fails the decision as stale.
        readPetition(player, runtime, gw, recordId);
        FormSessionBridge.open(serverPlayer, FormSessionUseCase.decisionReview(
                FormSessionUseCase.Action.PETITION_REVIEW,
                com.dwurdy.straja.domain.model.ReviewRef.encode(application.applicationId, application.version),
                application.applicationId));
        return true;
    }

    private static boolean openAdminForm(Player player,
                                         com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                         com.dwurdy.straja.application.port.out.PlayerGateway gw,
                                         com.dwurdy.straja.application.port.in.AdminRoleplayUseCase.Action required,
                                         String recordId) {
        boolean stillAvailable = runtime.adminRoleplay().availableActions(gw).stream()
                .anyMatch(a -> a.action() == required);
        if (!stillAvailable) {
            player.sendSystemMessage(refusal("straja.npc.admin_commissioner_only", "straja.remedy.ask_commissioner"));
            return true;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) return true;
        FormSessionUseCase.Request request = switch (required) {
            case AUTHORIZE -> new FormSessionUseCase.Request(
                    FormSessionUseCase.Action.ADMIN_AUTHORIZE, "",
                    Tr.t("Direct authorization"), Tr.t("The player's name and rank (1=Trainee … 5=Colonel)."),
                    java.util.List.of(
                            new FormSessionUseCase.Field(FormField.NAME, Tr.t("Player name"), 32, false),
                            new FormSessionUseCase.Field(FormField.RANK, Tr.t("Rank (1-4)"), 2, false)));
            case POLICY_SET -> new FormSessionUseCase.Request(
                    FormSessionUseCase.Action.ADMIN_POLICY_SET, "",
                    Tr.t("Change a rule"), Tr.t("The key from the rules list and its new value."),
                    java.util.List.of(
                            new FormSessionUseCase.Field(FormField.KEY, Tr.t("Key"), 80, false),
                            new FormSessionUseCase.Field(FormField.VALUE, Tr.t("Value"), 200, false)));
            case EMERGENCY_ALERT -> new FormSessionUseCase.Request(
                    FormSessionUseCase.Action.ADMIN_EMERGENCY_ALERT, "",
                    Tr.t("Emergency alert"), Tr.t("The message reaches every member online and those who log in while it is active."),
                    java.util.List.of(new FormSessionUseCase.Field(FormField.MESSAGE, Tr.t("Message"), 240, true)));
            case EMERGENCY_START -> new FormSessionUseCase.Request(
                    FormSessionUseCase.Action.ADMIN_EMERGENCY_START, "",
                    Tr.t("State of emergency"), Tr.t("Pay multiplier and required rounds (empty = configured values)."),
                    java.util.List.of(
                            new FormSessionUseCase.Field(FormField.MULTIPLIER, Tr.t("Pay multiplier"), 6, false, false),
                            new FormSessionUseCase.Field(FormField.ROUNDS, Tr.t("Required rounds"), 4, false, false),
                            new FormSessionUseCase.Field(FormField.REASON, Tr.t("Reason"), 240, false)));
            default -> null;
        };
        if (request == null) return true;
        FormSessionBridge.open(serverPlayer, request);
        return true;
    }

    private static boolean openReportReviewForm(Player player,
                                                com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                                com.dwurdy.straja.application.port.out.PlayerGateway gw,
                                                String recordId) {
        if (!(player instanceof ServerPlayer serverPlayer)) return true;
        FormSessionBridge.open(serverPlayer, new FormSessionUseCase.Request(
                FormSessionUseCase.Action.REPORT_REVIEW, recordId,
                Tr.t("Review report %s", recordId),
                Tr.t("Decision: accept, return (with a note) or call (audience)."),
                java.util.List.of(
                        FormSessionUseCase.fieldOf(com.dwurdy.straja.domain.model.ReviewForm.DECISION_REPORT, false),
                        FormSessionUseCase.fieldOf(com.dwurdy.straja.domain.model.ReviewForm.NOTE, true))));
        return true;
    }

    private static boolean openArchiveForm(Player player,
                                           com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                           com.dwurdy.straja.application.port.out.PlayerGateway gw,
                                           com.dwurdy.straja.application.port.in.ArchiveRoleplayUseCase.Action required,
                                           String recordId) {
        String expected = recordId == null ? "" : recordId;
        boolean stillAvailable = runtime.archiveRoleplay().availableActions(gw).stream()
                .anyMatch(a -> a.action() == required && expected.equals(a.recordId()));
        if (!stillAvailable) {
            player.sendSystemMessage(refusal("straja.npc.action_stale_archive", "straja.remedy.retry"));
            return true;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) return true;
        var limits = runtime.archiveRoleplay().limits();
        FormSessionUseCase.Request request = switch (required) {
            case CREATE_FOLDER -> new FormSessionUseCase.Request(
                    FormSessionUseCase.Action.ARCHIVE_FOLDER_CREATE, "",
                    Tr.t("New folder"), Tr.t("Fill in the details of the folder."),
                    java.util.List.of(
                            new FormSessionUseCase.Field(FormField.TITLE, Tr.t("Title"), limits.title(), false),
                            new FormSessionUseCase.Field(FormField.DEPARTMENT, Tr.t("Department"), 80, false)));
            case ISSUE_FOLDER -> new FormSessionUseCase.Request(
                    FormSessionUseCase.Action.ARCHIVE_FOLDER_ISSUE, expected,
                    Tr.t("Issue folder"), Tr.t("Enter the player who receives the folder."),
                    java.util.List.of(new FormSessionUseCase.Field(FormField.TARGET, Tr.t("Target"),
                            limits.target(), false)));
            case NEW_SHEET -> new FormSessionUseCase.Request(
                    FormSessionUseCase.Action.ARCHIVE_SHEET_NEW, expected,
                    Tr.t("New sheet"), Tr.t("Fill in the type and title of the sheet."),
                    java.util.List.of(
                            new FormSessionUseCase.Field(FormField.TYPE, Tr.t("Type"), 32, false),
                            new FormSessionUseCase.Field(FormField.TITLE, Tr.t("Title"), limits.title(), false)));
            case EDIT_SHEET -> new FormSessionUseCase.Request(
                    FormSessionUseCase.Action.ARCHIVE_SHEET_EDIT, expected,
                    Tr.t("Edit sheet"), Tr.t("Write the content of the document."),
                    java.util.List.of(new FormSessionUseCase.Field(FormField.CONTENT, Tr.t("Content"),
                            limits.content(), true)));
            case SET_RECIPIENTS -> new FormSessionUseCase.Request(
                    FormSessionUseCase.Action.ARCHIVE_RECIPIENTS, expected,
                    Tr.t("Recipients"), Tr.t("List the recipients, separated by commas."),
                    java.util.List.of(new FormSessionUseCase.Field(FormField.RECIPIENTS, Tr.t("Recipients"),
                            limits.recipients(), true)));
            case SIGN_SHEET -> new FormSessionUseCase.Request(
                    FormSessionUseCase.Action.ARCHIVE_SIGN, expected,
                    Tr.t("Sign document"), Tr.t("Note the reason for signing."),
                    java.util.List.of(new FormSessionUseCase.Field(FormField.REASON, Tr.t("Reason"),
                            limits.signatureReason(), false)));
            case COPY_SHEET -> new FormSessionUseCase.Request(
                    FormSessionUseCase.Action.ARCHIVE_COPY, expected,
                    Tr.t("Carbon copy"), Tr.t("Choose the number of copies and the recipients."),
                    java.util.List.of(
                            new FormSessionUseCase.Field(FormField.COUNT, Tr.t("Number of copies"), 10, false),
                            new FormSessionUseCase.Field(FormField.TARGETS, Tr.t("Recipients"),
                                    limits.recipients(), true)));
            case PACK_ENVELOPE -> new FormSessionUseCase.Request(
                    FormSessionUseCase.Action.ARCHIVE_ENVELOPE, expected,
                    Tr.t("Official envelope"), Tr.t("Enter the recipient of the envelope."),
                    java.util.List.of(new FormSessionUseCase.Field(FormField.TARGET, Tr.t("Target"),
                            limits.target(), false)));
            case ISSUE_DOCUMENT -> new FormSessionUseCase.Request(
                    FormSessionUseCase.Action.ARCHIVE_DOCUMENT_ISSUE, expected,
                    Tr.t("Issue document"), Tr.t("Enter the player who receives the document."),
                    java.util.List.of(new FormSessionUseCase.Field(FormField.TARGET, Tr.t("Target"),
                            limits.target(), false)));
            default -> null;
        };
        if (request == null) return true;
        FormSessionBridge.open(serverPlayer, request);
        return true;
    }

    /**
     * Revalidates the action against the player's fresh available-actions
     * projection before dispatch, so a stale button reports "no longer
     * available" instead of reaching the service. Services still re-check
     * authoritatively at mutation time.
     */
    private static boolean isStillValidForPlayer(String operation, String id,
                                                 com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                                 com.dwurdy.straja.application.port.out.PlayerGateway player) {
        return switch (operation) {
            case "faq", "more", "main" -> true;
            case "trades-enroll" -> runtime.v2Generators().professions().stream()
                    .anyMatch(p2 -> p2.equalsIgnoreCase(id));
            case "duty-checkpoint" -> {
                var view = runtime.guardDuty().dutyView(player);
                yield view != null && id.equals(view.checkpointId());
            }
            case "mission-join", "mission-accept", "mission-decline", "mission-complete",
                    "mission-report", "mission-fail", "mission-reward", "mission-reward-recover",
                    "mission-template-issue", "mission-invite" -> {
                var expected = missionActionFor(operation);
                yield expected != null && runtime.missionRoleplay().availableActions(player)
                        .stream().anyMatch(a -> a.action() == expected && id.equals(a.missionId()));
            }
            case "v2-mission-claim" -> {
                var mission = runtime.v2Missions().find(id);
                String uuid = player.uuid().toString();
                yield mission != null && (mission.v2Status
                        == com.dwurdy.straja.domain.model.MissionStatus.AVAILABLE
                        && uuid.equals(mission.beneficiaryUuid)
                        || uuid.equals(mission.actorUuid)
                        && (mission.v2Status == com.dwurdy.straja.domain.model.MissionStatus.CLAIMED
                        || mission.v2Status == com.dwurdy.straja.domain.model.MissionStatus.IN_PROGRESS
                        || mission.v2Status == com.dwurdy.straja.domain.model.MissionStatus.SUBMITTED));
            }
            case "custody-accept", "custody-refuse", "custody-release" -> {
                var expected = custodyActionFor(operation);
                yield expected != null && runtime.custodyRoleplay().availableActions(player)
                        .stream().anyMatch(a -> a.action() == expected && id.equals(a.recordId()));
            }
            case "frisk-accept", "frisk-decline" ->
                runtime.frisks().hasPending(player, id);
            // The board service checks the order and the reader again on use.
            case "board-take", "board-turn-in", "board-remove" -> true;
            case "surrender" -> runtime.surrenders().canSurrender(player);
            case "complaint-claim", "complaint-join", "complaint-leave", "complaint-report",
                    "complaint-review", "complaint-confirm", "complaint-withdraw" -> {
                var expected = complaintActionFor(operation);
                yield expected != null && runtime.complaintRoleplay().availableActions(player)
                        .stream().anyMatch(a -> a.action() == expected && id.equals(a.complaintId()));
            }
            case "fine-pay", "fine-refuse", "fine-appeal", "fine-appeal-review",
                    "fine-task-accept", "fine-task-complete", "fine-task-arrest",
                    "fine-task-reward" -> {
                var expected = fineActionFor(operation);
                yield expected != null && runtime.fineRoleplay().availableActions(player)
                        .stream().anyMatch(a -> a.action() == expected && id.equals(a.recordId()));
            }
            case "archive-folder-read", "archive-folder-issue", "archive-sheet-new",
                    "archive-sheet-read", "archive-sheet-edit", "archive-recipients",
                    "archive-sheet-submit", "archive-sheet-sign", "archive-sheet-copy",
                    "archive-sheet-envelope", "archive-sheet-issue", "archive-sheet-revoke" -> {
                var expected = archiveActionFor(operation);
                yield expected != null && runtime.archiveRoleplay().availableActions(player)
                        .stream().anyMatch(a -> a.action() == expected && id.equals(a.recordId()));
            }
            case "report-review" -> runtime.reportRoleplay().availableActions(player)
                    .stream().anyMatch(a -> a.action()
                            == com.dwurdy.straja.application.port.in.ReportUseCase.Action.REVIEW
                            && id.equals(a.reportId()));
            case "audience-review" -> runtime.audienceRoleplay().availableActions(player)
                    .stream().anyMatch(a -> a.action()
                            == com.dwurdy.straja.application.port.in.AudienceUseCase.Action.REVIEW
                            && id.equals(a.requestId()));
            case "join-read", "join-review" -> {
                // Same reviewer binding as promotion petitions: the clicker
                // must be the Comisar and the request must still be pending.
                var request = runtime.v2JoinRequests().find(id);
                yield runtime.playerQueries().isCommissioner(player)
                        && request != null && request.status
                        == com.dwurdy.straja.domain.model.JoinRequestStatus.PENDING;
            }
            case "petition-read", "petition-review" -> {
                // Reviewer-bound and record-live: the Comisar decides every
                // petition; any officer may open part-time asks, and only
                // while it still awaits a decision.
                var application = runtime.v2Promotions().find(id);
                yield application != null && application.status
                        == com.dwurdy.straja.domain.model.PromotionStatus.READY_FOR_APPROVAL
                        && petitionReviewer(player, runtime, application.targetGrade);
            }
            case "incident-accept", "incident-join", "incident-leave", "incident-resolve" ->
                    runtime.expansionRoleplay().activeIncidents(player).stream()
                            .anyMatch(incident -> id.equals(incident.id()));
            case "bolo-cancel" -> runtime.expansionRoleplay().activeBolos(player).stream()
                    .anyMatch(bolo -> id.equals(bolo.id()));
            case "dispatch-accept" -> runtime.dispatch().board().stream()
                    .anyMatch(call -> id.equals(call.id) && "OPEN".equals(call.status));
            case "dispatch-decline" -> runtime.dispatch().board().stream()
                    .anyMatch(call -> id.equals(call.id) && "OPEN".equals(call.status)
                            && (player.uuid() == null
                                || !call.declined.contains(player.uuid().toString())));
            // FUN-1: delegation ops re-gate authority inside the service on
            // every click — a stale console click resolves safely anyway.
            case "delegation-mode", "delegation-window", "delegation-revoke" -> true;
            case "evidence-deposit", "evidence-return", "evidence-transfer", "evidence-destroy" -> runtime.evidence().recordsFor(player).stream()
                    .anyMatch(record -> id.equals(record.id));
            case "admin-dossier", "admin-promote", "admin-demote", "admin-suspend",
                    "admin-fire", "admin-reinstate" -> {
                var expected = adminActionFor(operation);
                yield expected != null && runtime.adminRoleplay().isStillValid(player, expected, id);
            }
            case "tool-npc-assign" ->
                    // A first-time bind has no record yet — the button stays
                    // valid while the clicker is still an authorized holder;
                    // npcAssign re-gates and validates the role anyway.
                    id.length() > 37 && runtime.adminTools().isToolHolder(player);
            case "tool-npc-rename", "tool-npc-skin", "tool-npc-remove",
                    "tool-npc-remove-confirm", "tool-npc-record" ->
                    runtime.adminTools().npcStillRegistered(id);
            case "tool-survey-stamp" -> runtime.adminTools().surveyPending(player);
            case "armory-buy" -> runtime.armory().offers(player).stream()
                    .anyMatch(o -> !o.reserve() && id.equals(o.key()));
            case "armory-reserve" -> runtime.armory().offers(player).stream()
                    .anyMatch(o -> o.reserve() && id.equals(o.key()));
            // FUN-11 parole rows re-verify the live docket — a decided or
            // lapsed hearing can never be clicked twice.
            case "parole-review" -> {
                var hearing = runtime.parole().findHearing(id);
                yield hearing != null && runtime.parole().officerCapable(player)
                        && ("FILED".equals(hearing.status) || "HEARING".equals(hearing.status));
            }
            case "parole-open" -> {
                var hearing = runtime.parole().findHearing(id);
                yield hearing != null && "FILED".equals(hearing.status)
                        && runtime.parole().officerCapable(player);
            }
            case "parole-decide-paroled", "parole-decide-denied",
                    "parole-decide-conditional" -> {
                var hearing = runtime.parole().findHearing(id);
                yield hearing != null && "HEARING".equals(hearing.status)
                        && runtime.parole().officerCapable(player);
            }
            case "parole-object" -> {
                String victim = player.uuid() == null ? "" : player.uuid().toString();
                yield runtime.parole().openObjectionsFor(victim).contains(id);
            }
            case "parole-advocate-answer" -> {
                String advocate = player.uuid() == null ? "" : player.uuid().toString();
                yield ("accept".equals(id) || "decline".equals(id))
                        && runtime.parole().advocacyAskFor(advocate) != null;
            }
            // FUN-7/8 board rows — record-live checks; the service still
            // re-gates rank and window on every dispatch.
            case "manhunt-calloff" -> runtime.manhunts().activeHunts().stream()
                    .anyMatch(h -> id.equals(h.id));
            case "transfer-join", "transfer-pickup", "transfer-cancel" ->
                    runtime.transfers().liveTransfers().stream()
                            .anyMatch(t -> id.equals(t.id));
            case "bounty-cancel" -> runtime.bounties().activeBounties().stream()
                    .anyMatch(r -> id.equals(r.id));
            default -> false;
        };
    }

    /**
     * The petitions this reviewer may act on: all of them for the Comisar;
     * part-time asks for an active officer.
     */
    private static java.util.List<com.dwurdy.straja.domain.model.PromotionApplication>
            reviewablePetitions(com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                com.dwurdy.straja.application.port.out.PlayerGateway player) {
        boolean commissioner = runtime.playerQueries().isCommissioner(player);
        return runtime.v2Promotions().pendingPetitions().stream()
                .filter(application -> commissioner
                        || petitionReviewer(player, runtime, application.targetGrade))
                .toList();
    }

    /**
     * Who may open a promotion petition: the Comisar decides everything; any
     * active officer may stamp a part-time step (specialist advancement by
     * design needs no Comisar wait).
     */
    private static boolean petitionReviewer(
            com.dwurdy.straja.application.port.out.PlayerGateway player,
            com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
            com.dwurdy.straja.domain.model.CareerGrade target) {
        if (runtime.playerQueries().isCommissioner(player)) return true;
        if (target == null || target.fullTimeRequired()) return false;
        var record = runtime.v2Personnel().find(player.uuid().toString());
        return record != null && record.active()
                && record.careerGrade != null && record.careerGrade.isOfficer();
    }

    private static com.dwurdy.straja.application.port.in.AdminRoleplayUseCase.Action
            adminActionFor(String operation) {
        return switch (operation) {
            case "admin-dossier" -> com.dwurdy.straja.application.port.in.AdminRoleplayUseCase.Action.DOSSIER;
            case "admin-promote" -> com.dwurdy.straja.application.port.in.AdminRoleplayUseCase.Action.PROMOTE;
            case "admin-demote" -> com.dwurdy.straja.application.port.in.AdminRoleplayUseCase.Action.DEMOTE;
            case "admin-suspend" -> com.dwurdy.straja.application.port.in.AdminRoleplayUseCase.Action.SUSPEND;
            case "admin-fire" -> com.dwurdy.straja.application.port.in.AdminRoleplayUseCase.Action.FIRE;
            case "admin-reinstate" -> com.dwurdy.straja.application.port.in.AdminRoleplayUseCase.Action.REINSTATE;
            default -> null;
        };
    }

    private static com.dwurdy.straja.application.port.in.MissionRoleplayUseCase.Action
            missionActionFor(String operation) {
        return switch (operation) {
            case "mission-join" -> com.dwurdy.straja.application.port.in.MissionRoleplayUseCase.Action.JOIN;
            case "mission-accept" -> com.dwurdy.straja.application.port.in.MissionRoleplayUseCase.Action.ACCEPT;
            case "mission-decline" -> com.dwurdy.straja.application.port.in.MissionRoleplayUseCase.Action.DECLINE;
            case "mission-complete" -> com.dwurdy.straja.application.port.in.MissionRoleplayUseCase.Action.COMPLETE;
            case "mission-report" -> com.dwurdy.straja.application.port.in.MissionRoleplayUseCase.Action.REPORT;
            case "mission-fail" -> com.dwurdy.straja.application.port.in.MissionRoleplayUseCase.Action.FAIL;
            case "mission-reward" -> com.dwurdy.straja.application.port.in.MissionRoleplayUseCase.Action.CLAIM_REWARD;
            case "mission-reward-recover" -> com.dwurdy.straja.application.port.in.MissionRoleplayUseCase.Action.RECOVER_REWARD;
            case "mission-template-issue" -> com.dwurdy.straja.application.port.in.MissionRoleplayUseCase.Action.ISSUE_TEMPLATE;
            case "mission-invite" -> com.dwurdy.straja.application.port.in.MissionRoleplayUseCase.Action.INVITE;
            default -> null;
        };
    }

    private static com.dwurdy.straja.application.port.in.CustodyRoleplayUseCase.Action
            custodyActionFor(String operation) {
        return switch (operation) {
            case "custody-accept" -> com.dwurdy.straja.application.port.in.CustodyRoleplayUseCase.Action.ACCEPT_REQUEST;
            case "custody-refuse" -> com.dwurdy.straja.application.port.in.CustodyRoleplayUseCase.Action.REFUSE_REQUEST;
            case "custody-release" -> com.dwurdy.straja.application.port.in.CustodyRoleplayUseCase.Action.RELEASE_TARGET;
            default -> null;
        };
    }

    private static com.dwurdy.straja.application.port.in.ComplaintRoleplayUseCase.Action
            complaintActionFor(String operation) {
        return switch (operation) {
            case "complaint-claim" -> com.dwurdy.straja.application.port.in.ComplaintRoleplayUseCase.Action.CLAIM;
            case "complaint-join" -> com.dwurdy.straja.application.port.in.ComplaintRoleplayUseCase.Action.JOIN;
            case "complaint-leave" -> com.dwurdy.straja.application.port.in.ComplaintRoleplayUseCase.Action.LEAVE;
            case "complaint-report" -> com.dwurdy.straja.application.port.in.ComplaintRoleplayUseCase.Action.REPORT;
            case "complaint-review" -> com.dwurdy.straja.application.port.in.ComplaintRoleplayUseCase.Action.REVIEW;
            case "complaint-confirm" -> com.dwurdy.straja.application.port.in.ComplaintRoleplayUseCase.Action.CONFIRM;
            case "complaint-withdraw" -> com.dwurdy.straja.application.port.in.ComplaintRoleplayUseCase.Action.WITHDRAW;
            default -> null;
        };
    }

    private static com.dwurdy.straja.application.port.in.FineRoleplayUseCase.Action
            fineActionFor(String operation) {
        return switch (operation) {
            case "fine-pay" -> com.dwurdy.straja.application.port.in.FineRoleplayUseCase.Action.PAY;
            case "fine-refuse" -> com.dwurdy.straja.application.port.in.FineRoleplayUseCase.Action.REFUSE;
            case "fine-appeal" -> com.dwurdy.straja.application.port.in.FineRoleplayUseCase.Action.APPEAL;
            case "fine-appeal-review" -> com.dwurdy.straja.application.port.in.FineRoleplayUseCase.Action.REVIEW_APPEAL;
            case "fine-task-accept" -> com.dwurdy.straja.application.port.in.FineRoleplayUseCase.Action.ACCEPT_TASK;
            case "fine-task-complete" -> com.dwurdy.straja.application.port.in.FineRoleplayUseCase.Action.COMPLETE_TASK;
            case "fine-task-arrest" -> com.dwurdy.straja.application.port.in.FineRoleplayUseCase.Action.ARREST_TASK;
            case "fine-task-reward" -> com.dwurdy.straja.application.port.in.FineRoleplayUseCase.Action.CLAIM_TASK_REWARD;
            default -> null;
        };
    }

    private static com.dwurdy.straja.application.port.in.ArchiveRoleplayUseCase.Action
            archiveActionFor(String operation) {
        return switch (operation) {
            case "archive-folder-read" -> com.dwurdy.straja.application.port.in.ArchiveRoleplayUseCase.Action.READ_FOLDER;
            case "archive-folder-issue" -> com.dwurdy.straja.application.port.in.ArchiveRoleplayUseCase.Action.ISSUE_FOLDER;
            case "archive-sheet-new" -> com.dwurdy.straja.application.port.in.ArchiveRoleplayUseCase.Action.NEW_SHEET;
            case "archive-sheet-read" -> com.dwurdy.straja.application.port.in.ArchiveRoleplayUseCase.Action.READ_SHEET;
            case "archive-sheet-edit" -> com.dwurdy.straja.application.port.in.ArchiveRoleplayUseCase.Action.EDIT_SHEET;
            case "archive-recipients" -> com.dwurdy.straja.application.port.in.ArchiveRoleplayUseCase.Action.SET_RECIPIENTS;
            case "archive-sheet-submit" -> com.dwurdy.straja.application.port.in.ArchiveRoleplayUseCase.Action.SUBMIT_SHEET;
            case "archive-sheet-sign" -> com.dwurdy.straja.application.port.in.ArchiveRoleplayUseCase.Action.SIGN_SHEET;
            case "archive-sheet-copy" -> com.dwurdy.straja.application.port.in.ArchiveRoleplayUseCase.Action.COPY_SHEET;
            case "archive-sheet-envelope" -> com.dwurdy.straja.application.port.in.ArchiveRoleplayUseCase.Action.PACK_ENVELOPE;
            case "archive-sheet-issue" -> com.dwurdy.straja.application.port.in.ArchiveRoleplayUseCase.Action.ISSUE_DOCUMENT;
            case "archive-sheet-revoke" -> com.dwurdy.straja.application.port.in.ArchiveRoleplayUseCase.Action.REVOKE_SHEET;
            default -> null;
        };
    }

    private static List<NpcPlayerSurface.ChatAction> stateAwareActions(
            String roleId, com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
            com.dwurdy.straja.application.port.out.PlayerGateway gateway) {
        if (runtime == null) return List.of();
        var actions = new ArrayList<NpcPlayerSurface.ChatAction>();
        switch (NpcPlayerSurface.routeFor(roleId)) {
            case SECRETARY -> {
                actions.addAll(NpcPlayerSurface.incidentActions(
                        runtime.expansionRoleplay().activeIncidents(gateway)));
                actions.addAll(NpcPlayerSurface.boloActions(
                        runtime.expansionRoleplay().activeBolos(gateway)));
                actions.addAll(NpcPlayerSurface.dutyActions(
                        runtime.guardDuty().dutyView(gateway)));
                actions.addAll(NpcPlayerSurface.missionActions(
                        runtime.missionRoleplay().availableActions(gateway)));
                actions.addAll(NpcPlayerSurface.complaintActions(
                        runtime.complaintRoleplay().availableActions(gateway),
                        NpcPlayerSurface.RoleRoute.SECRETARY));
                actions.addAll(NpcPlayerSurface.fineActions(
                        runtime.fineRoleplay().availableActions(gateway),
                        NpcPlayerSurface.RoleRoute.SECRETARY));
                actions.addAll(NpcPlayerSurface.reportActions(
                        runtime.reportRoleplay().availableActions(gateway),
                        NpcPlayerSurface.RoleRoute.SECRETARY));
                actions.addAll(NpcPlayerSurface.audienceActions(
                        runtime.audienceRoleplay().availableActions(gateway),
                        NpcPlayerSurface.RoleRoute.SECRETARY));
                actions.addAll(NpcPlayerSurface.adminActions(
                        runtime.adminRoleplay().availableActions(gateway)));
                actions.addAll(NpcPlayerSurface.petitionActions(
                        runtime.guardRecruitment().petitionTarget(gateway),
                        reviewablePetitions(runtime, gateway),
                        grade -> runtime.policies().rankName(grade),
                        runtime.playerQueries()::displayName));
                if (runtime.playerQueries().isCommissioner(gateway)) {
                    actions.add(new NpcPlayerSurface.ChatAction(Tr.t("Reputation history"), "reputation-view"));
                    actions.add(new NpcPlayerSurface.ChatAction(Tr.t("Correct reputation"), "reputation-correction"));
                    actions.add(new NpcPlayerSurface.ChatAction(Tr.t("Arrest records"), "arrest-record-admin"));
                    actions.add(new NpcPlayerSurface.ChatAction(Tr.t("Evidence and chain of custody"), "evidence-list"));
                }
                // FUN-11: the parole docket row for every reviewing officer —
                // the digest's parole-review rows already reach the Comisar
                // through the delegation console below.
                if (runtime.parole().officerCapable(gateway)
                        && (runtime.policies().paroleEnabled || !runtime.parole().reviewDocket().isEmpty())) {
                    actions.add(new NpcPlayerSurface.ChatAction(
                            Tr.t("Release cases"), "parole-docket"));
                }
                // Announced absence — the member-facing notice that keeps a
                // week offline from costing the roster spot rides the desk.
                var memberState = runtime.playerQueries().readState(gateway);
                if (memberState != null && memberState.rank > 0
                        && !memberState.fired && !memberState.resigned) {
                    actions.add(new NpcPlayerSurface.ChatAction(
                            Tr.t("Announce an absence"), "absence-declare"));
                }
                // FUN-1 parity (NPCDM-4): the delegation console joins the
                // native surface. The service itself gates the view to
                // delegation authorities — the Comisar today — so viewers
                // without authority receive an empty view and emit nothing.
                actions.addAll(NpcPlayerSurface.delegationActions(
                        runtime.delegation().surface(gateway)));
            }
            case JAILER -> {
                actions.addAll(NpcPlayerSurface.custodyActions(
                        runtime.custodyRoleplay().availableActions(gateway),
                        runtime.playerQueries()::displayName));
                // FUN-11: the jailer desk is the prisoner's parole window —
                // filing, advocacy, bail and check-in rows ride the same
                // snapshot the status page shows.
                String paroleUuid = gateway.uuid() == null
                        ? "" : gateway.uuid().toString();
                actions.addAll(NpcPlayerSurface.paroleActions(
                        runtime.parole().surface(paroleUuid),
                        runtime.parole().officerCapable(gateway)));
                // FUN-9/10: the rest of the detention loop — the prisoner's
                // repeated work (jobs, market, IOU, bribe, debt, bail,
                // surrender) and the guard's shift verbs ride desk rows
                // instead of typed commands. Pending consent answers surface
                // as rows too; every verb still revalidates in service.
                var recStatus = runtime.prisonRoleplay().registerStatus(gateway);
                boolean hasSentence = runtime.prisonRoleplay().activeSentence(gateway) != null;
                actions.addAll(NpcPlayerSurface.prisonLoopActions(
                        hasSentence,
                        recStatus == com.dwurdy.straja.domain.model.PrisonerStatus.IN_CELL,
                        recStatus == com.dwurdy.straja.domain.model.PrisonerStatus.IN_CAMP,
                        runtime.bounties().activeFor(paroleUuid) != null));
                if (!hasSentence) {
                    // Third-party bail: a visitor or guard pays a prisoner's
                    // cauțiune — the form asks for the name; the service re-checks.
                    actions.add(new NpcPlayerSurface.ChatAction(
                            Tr.t("Pay another prisoner's bail"), "bail-other"));
                }
                var jailerState = runtime.playerQueries().readState(gateway);
                actions.addAll(NpcPlayerSurface.guardCustodyActions(
                        runtime.playerQueries().isOnDutyGuard(gateway),
                        jailerState != null
                                && jailerState.rank >= runtime.policies().bountyMinPosterRank
                                || runtime.playerQueries().isCommissioner(gateway)));
                if (runtime.escapes().pendingBribeFor(paroleUuid)) {
                    actions.add(new NpcPlayerSurface.ChatAction(Tr.t("Accept the bribe"), "bribe-accept"));
                    actions.add(new NpcPlayerSurface.ChatAction(Tr.t("Refuse the bribe"), "bribe-decline"));
                }
                if (runtime.prisonJobs().pendingTradeFor(paroleUuid)) {
                    actions.add(new NpcPlayerSurface.ChatAction(Tr.t("Accept the trade"), "trade-accept"));
                    actions.add(new NpcPlayerSurface.ChatAction(Tr.t("Refuse the trade"), "trade-decline"));
                }
            }
            case ARCHIVIST -> {
                actions.addAll(NpcPlayerSurface.archiveActions(
                        runtime.archiveRoleplay().availableActions(gateway)));
                actions.addAll(NpcPlayerSurface.evidenceActions(
                        runtime.evidence().recordsFor(gateway)));
            }
            case TRAINER -> {
                var guardState = runtime.playerQueries().readState(gateway);
                // The physical Instructor also owns admission. Keep the
                // recruiter role alias working, but never spawn or require a
                // second admission NPC.
                if (guardState != null && !guardState.fired && !guardState.suspended && !guardState.resigned
                        && guardState.rank < com.dwurdy.straja.domain.model.Rank.TRAINEE.level()
                        && (guardState.invited || "APPLIED".equals(guardState.applicationState))) {
                    actions.add(new NpcPlayerSurface.ChatAction(runtime.policies().quizEnabled
                            ? Tr.t("Admission exam") : Tr.t("Join Straja"), "quiz-answer"));
                }
                actions.addAll(NpcPlayerSurface.trainingActions(
                        runtime.guardRecruitment().trainingView(gateway)));
            }
            case ARMORER -> actions.addAll(NpcPlayerSurface.armoryActions(
                    runtime.armory().offers(gateway)));
            case COMMANDER -> {
                String playerId = gateway.uuid().toString();
                var army = runtime.army();
                var unit = army.unitFor(playerId);
                var record = runtime.v2Personnel().find(playerId);
                boolean military = record != null && record.active()
                        && (record.careerGrade == null || !record.careerGrade.isProfessional());
                if (unit == null) {
                    if (military) {
                        actions.add(new NpcPlayerSurface.ChatAction(
                                Tr.t("Join the unit"), "army-enlist"));
                    }
                } else {
                    var op = army.nextOpFor(unit.unitId);
                    if (op != null && op.status
                            == com.dwurdy.straja.domain.model.ArmyOperation.Status.ACTIVE
                            && !op.ensureParticipants().contains(playerId)) {
                        actions.add(new NpcPlayerSurface.ChatAction(
                                Tr.t("Report for: %s", op.kind.label()), "army-report"));
                    } else if (op != null && op.status
                            == com.dwurdy.straja.domain.model.ArmyOperation.Status.SCHEDULED
                            && !op.ensureSignups().contains(playerId)) {
                        long minutes = Math.max(0,
                                (op.scheduledStart - runtime.nowMillis()) / 60_000L);
                        actions.add(new NpcPlayerSurface.ChatAction(
                                Tr.t("Sign up: %s (starts in %s min)", op.kind.label(), minutes),
                                "army-signup"));
                    }
                    if (record != null && record.active() && record.careerGrade != null
                            && record.careerGrade.isOfficer()) {
                        actions.add(new NpcPlayerSurface.ChatAction(
                                Tr.t("Plan training"), "army-plan-instructie"));
                        actions.add(new NpcPlayerSurface.ChatAction(
                                Tr.t("Plan a patrol"), "army-plan-patrula"));
                        actions.add(new NpcPlayerSurface.ChatAction(
                                Tr.t("Plan an exercise"), "army-plan-exercitiu"));
                    }
                    actions.add(new NpcPlayerSurface.ChatAction(
                            Tr.t("Leave the unit"), "army-leave"));
                }
            }
            case RECEPTIONIST -> {
                actions.addAll(NpcPlayerSurface.complaintActions(
                        runtime.complaintRoleplay().availableActions(gateway),
                        NpcPlayerSurface.RoleRoute.RECEPTIONIST));
                actions.addAll(NpcPlayerSurface.fineActions(
                        runtime.fineRoleplay().availableActions(gateway),
                        NpcPlayerSurface.RoleRoute.RECEPTIONIST));
                actions.addAll(NpcPlayerSurface.roomActions(
                        runtime.roomRoleplay().canRelease(gateway)));
                actions.addAll(NpcPlayerSurface.joinActions(
                        runtime.playerQueries().isCommissioner(gateway)
                                ? runtime.v2JoinRequests().pending()
                                : java.util.List.of(),
                        runtime.playerQueries()::displayName));
                // FUN-11: the civil seat of the parole loop — victims see an
                // objection row per open hearing, asked advocates get their
                // accept/decline pair on the desk instead of a typed command.
                String civilUuid = gateway.uuid() == null
                        ? "" : gateway.uuid().toString();
                actions.addAll(NpcPlayerSurface.paroleCivilActions(
                        runtime.parole().openObjectionsFor(civilUuid),
                        runtime.parole().advocacyAskFor(civilUuid)));
            }
            default -> {}
        }
        return actions;
    }

    // ------------------------------------------------------------ commander: army desk

    private static void armyEnlist(com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                   com.dwurdy.straja.application.port.out.PlayerGateway player) {
        try {
            var unit = runtime.army().enlist(player.uuid().toString());
            player.tell(Tr.t("You joined %s: %s members, training %s/100.", unit.name,
                    unit.ensureMembers().size(), unit.readiness));
        } catch (IllegalStateException denied) {
            armyRefuse(player, denied);
        }
    }

    private static void armySignup(com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                   com.dwurdy.straja.application.port.out.PlayerGateway player) {
        try {
            var op = runtime.army().signup(player.uuid().toString());
            player.tell(Tr.t("Signed up for %s; report when it starts.", op.kind.label()));
        } catch (IllegalStateException denied) {
            armyRefuse(player, denied);
        }
    }

    private static void armyReport(com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                   com.dwurdy.straja.application.port.out.PlayerGateway player) {
        try {
            var op = runtime.army().report(player.uuid().toString());
            player.tell(Tr.t("Present at %s: %s/%s present.", op.kind.label(), op.ensureParticipants().size(),
                    op.ensureSignups().size()));
        } catch (IllegalStateException denied) {
            armyRefuse(player, denied);
        }
    }

    /**
     * Status/history read model: members see their own unit; anyone else
     * (civilians, visitors, tradespeople) gets the public bulletin of the
     * local station's unit — the desk informs, it doesn't lock people out.
     */
    private static com.dwurdy.straja.domain.model.ArmyUnit armyUnitForView(
            com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
            com.dwurdy.straja.application.port.out.PlayerGateway player) {
        var unit = runtime.army().unitFor(player.uuid().toString());
        if (unit != null) {
            return unit;
        }
        var record = runtime.v2Personnel().find(player.uuid().toString());
        String station = record == null || record.homeStationId == null
                || record.homeStationId.isBlank() ? "hq" : record.homeStationId;
        unit = runtime.army().unitForStationId(station);
        if (unit == null) {
            player.tell(Tr.t("No military unit has been formed at station %s yet.", station));
        }
        return unit;
    }

    /**
     * The player's unit, or null after telling them exactly why there is
     * none: civilians hear "members only", professional-track members hear
     * "military only", and military-track members get the enlist pointer.
     */
    private static com.dwurdy.straja.domain.model.ArmyUnit armyUnitOrRefuse(
            com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
            com.dwurdy.straja.application.port.out.PlayerGateway player) {
        String playerId = player.uuid().toString();
        var unit = runtime.army().unitFor(playerId);
        if (unit != null) return unit;
        var record = runtime.v2Personnel().find(playerId);
        if (record == null || !record.active()) {
            player.refuse("straja.army.member_required", "straja.remedy.reception");
        } else if (record.careerGrade != null && record.careerGrade.isProfessional()) {
            player.refuse("straja.army.military_only", "straja.remedy.ask_commissioner");
        } else {
            player.refuse("straja.army.not_in_unit", "straja.remedy.enlist");
        }
        return null;
    }

    /**
     * Every surface gates the leave behind a YES/NO step: the native desk shows
     * the confirm page; here (chat tokens, bound providers) the ask prints a
     * one-use confirm token instead.
     */
    private static void armyLeaveAsk(com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                     Player entity,
                                     com.dwurdy.straja.application.port.out.PlayerGateway player) {
        var unit = armyUnitOrRefuse(runtime, player);
        if (unit == null || entity == null) {
            return;
        }
        String token = NpcInteractionService.issueActionToken(
                entity.getUUID(), "army-leave-confirm");
        entity.sendSystemMessage(Component.literal(Tr.t("%sYou are leaving \"%s\"; your operation sign-ups will be canceled. ", com.dwurdy.straja.domain.model.Text.STRAJA_PREFIX, unit.name))
                .append(Component.literal(Tr.t("[Confirm]"))
                        .withStyle(style -> style
                                .withColor(ChatFormatting.RED)
                                .withUnderlined(true)
                                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                        Component.literal(Tr.t("Click to confirm."))))
                                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                                        "/straja npc-action " + token)))));
    }

    private static void armyLeave(com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                  com.dwurdy.straja.application.port.out.PlayerGateway player) {
        if (runtime.army().leave(player.uuid().toString())) {
            player.tell(Tr.t("You left the military unit."));
        } else {
            armyUnitOrRefuse(runtime, player);
        }
    }

    private static void armyPlan(com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                 com.dwurdy.straja.application.port.out.PlayerGateway player,
                                 com.dwurdy.straja.domain.model.ArmyOperation.Kind kind) {
        try {
            var unit = armyUnitOrRefuse(runtime, player);
            if (unit == null) {
                return;
            }
            var op = runtime.army().schedule(player.uuid().toString(), unit.unitId, kind,
                    runtime.army().musterDelayMs(), runtime.army().activeWindowMs());
            player.tell(Tr.t("Operation planned: %s: sign-up is open, muster starts in %s min.",
                    op.kind.label(),
                    runtime.policies().armyMusterDelayMinutes));
        } catch (IllegalStateException denied) {
            armyRefuse(player, denied);
        }
    }

    private static void tellArmyStatus(com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                       com.dwurdy.straja.application.port.out.PlayerGateway player) {
        var unit = armyUnitForView(runtime, player);
        if (unit == null) {
            return;
        }
        String commander = unit.commanderUuid.isBlank() ? "—"
                : runtime.playerQueries().displayName(unit.commanderUuid);
        player.tell(Tr.t("%s | commander: %s | members: %s | training: %s/100 | operations: %s won, %s lost", unit.name, commander, unit.ensureMembers().size(), unit.readiness,
                unit.operationsCompleted, unit.operationsFailed));
        var op = runtime.army().nextOpFor(unit.unitId);
        if (op == null) {
            player.tell(runtime.policies().armyEnabled && runtime.policies().armyAutoIntervalMinutes > 0
                    ? Tr.t("The next operation schedules itself; come back soon.")
                    : Tr.t("No operation is planned."));
        } else if (op.status == com.dwurdy.straja.domain.model.ArmyOperation.Status.ACTIVE) {
            player.tell(Tr.t("Operation under way: %s; %s/%s present. Report in!", op.kind.label(),
                    op.ensureParticipants().size(), op.ensureSignups().size()));
        } else {
            long minutes = Math.max(0, (op.scheduledStart - runtime.nowMillis()) / 60_000L);
            player.tell(Tr.t("Scheduled operation: %s: starts in %s min | signed up: %s", op.kind.label(),
                    minutes, op.ensureSignups().size()));
        }
    }

    private static void tellArmyHistory(com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
                                        com.dwurdy.straja.application.port.out.PlayerGateway player) {
        var unit = armyUnitForView(runtime, player);
        if (unit == null) {
            return;
        }
        var history = runtime.army().historyFor(unit.unitId, 5);
        if (history.isEmpty()) {
            player.tell(Tr.t("%s: no history: the first operation is under way or being planned.",
                    unit.name));
            return;
        }
        player.tell(Tr.t("%s: latest operations:", unit.name));
        history.forEach(op -> player.tell("  " + op.kind.label() + " | "
                + (op.status == com.dwurdy.straja.domain.model.ArmyOperation.Status.COMPLETED
                        ? Tr.t("success") : Tr.t("failed"))
                + " | " + op.resultNote
                + (op.awardedBlocks > 0 ? Tr.t(" | +%s blocks", op.awardedBlocks) : "")));
    }

    private static void armyRefuse(com.dwurdy.straja.application.port.out.PlayerGateway player,
                                   IllegalStateException error) {
        switch (error.getMessage() == null ? "" : error.getMessage()) {
            case com.dwurdy.straja.application.service.ArmyService.FEATURE_OFF ->
                    player.refuse("straja.feature.off", "straja.remedy.ask_commissioner");
            case "STRAJA_MEMBER_REQUIRED" ->
                    player.refuse("straja.army.member_required", "straja.remedy.reception");
            case "MILITARY_TRACK_REQUIRED" ->
                    player.refuse("straja.army.military_only", "straja.remedy.ask_commissioner");
            case "NOT_IN_UNIT" ->
                    player.refuse("straja.army.not_in_unit", "straja.remedy.enlist");
            case "NO_OPERATION_SCHEDULED" ->
                    player.refuse("straja.army.no_op_scheduled", "straja.remedy.wait");
            case "NO_OPERATION_ACTIVE" ->
                    player.refuse("straja.army.no_op_active", "straja.remedy.wait");
            case "ALREADY_SIGNED" ->
                    player.refuse("straja.army.already_signed", "straja.remedy.wait");
            case "DENIED_ARMY_COMMAND" ->
                    player.refuse("straja.army.officers_only", "straja.remedy.commander");
            case "OP_ALREADY_OPEN" ->
                    player.refuse("straja.army.op_open", "straja.remedy.wait");
            default ->
                    player.refuse("straja.army.error", "straja.remedy.fix_retry", error.getMessage());
        }
    }

    private static com.dwurdy.straja.application.port.out.PlayerGateway gateway(
            Player player, ServerLevel level) {
        return new com.dwurdy.straja.adapter.out.minecraft.MinecraftPlayerGateway(
                level.getServer(), player.getUUID());
    }

    public static boolean onHurt(String roleId, StrajaNpcEntity npc, DamageSource source, float amount) {
        // Desk NPCs stay immune. Officer roles take real damage when
        // officerMayTakeDamage allows it so LivingDamage/Death events fire.
        return !(isOfficerRole(roleId) && officerMayTakeDamage(npc, source));
    }

    /** Institutional officers: attacking one is assault on the institution. */
    public static boolean isOfficerRole(String roleId) {
        return JAILER.equals(roleId) || PATRULIER.equals(roleId);
    }

    /**
     * True when the source should damage the officer. Damage must pass for
     * {@code LivingDamageEvent.Post}/{@code LivingDeathEvent} to reach the
     * civic assault service; when {@code jailerGuardImmunity} is on, on-duty
     * guards deal no damage (matching the service-level activeGuard filter).
     */
    public static boolean officerMayTakeDamage(StrajaNpcEntity npc, DamageSource source) {
        if (!isOfficerRole(npc.getRoleId())) return false;
        var runtime = com.dwurdy.straja.bootstrap.StrajaRuntime.get();
        if (runtime == null || !(npc.level() instanceof ServerLevel level)) return false;
        boolean onDutyGuard = false;
        if (source.getEntity() instanceof Player player) {
            onDutyGuard = runtime.playerQueries().isOnDutyGuard(gateway(player, level));
        }
        return runtime.policies().jailerDamageAllowed(onDutyGuard);
    }
}
