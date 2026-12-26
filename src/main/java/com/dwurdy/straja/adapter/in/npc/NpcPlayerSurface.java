package com.dwurdy.straja.adapter.in.npc;

import com.dwurdy.straja.domain.model.Tr;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Minecraft-free role plan shared by NPC routing and its player guidance.
 * Public since the desk-menu adapter reads the same surface model.
 */
public final class NpcPlayerSurface {
    static final String NPC_ACTION_COMMAND = "/straja npc-action ";
    private static final Pattern RECORD_ID = Pattern.compile("[A-Za-z0-9_-]{1,80}");
    private static final Set<String> PARAMETERIZED_ACTIONS = Set.of(
            "mission-join", "mission-accept", "mission-decline", "mission-report", "mission-fail",
            "mission-complete", "mission-reward", "mission-reward-recover", "mission-template-issue",
            "mission-invite", "v2-mission-claim",
            "custody-accept", "custody-refuse", "custody-release",
            "frisk-accept", "frisk-decline",
            "board-take", "board-turn-in", "board-remove",
            "complaint-claim", "complaint-join", "complaint-leave", "complaint-report",
            "complaint-review", "complaint-confirm", "complaint-withdraw",
            "fine-pay", "fine-refuse", "fine-task-accept", "fine-task-complete", "fine-task-arrest",
            "fine-task-reward", "fine-appeal", "fine-appeal-review",
            "archive-folder-read", "archive-folder-issue", "archive-sheet-new",
            "archive-sheet-read", "archive-sheet-edit", "archive-recipients",
            "archive-sheet-submit", "archive-sheet-sign", "archive-sheet-copy",
            "archive-sheet-envelope", "archive-sheet-issue", "archive-sheet-revoke",
            "more", "main",
            "report-review", "audience-review",
            "petition-read", "petition-review",
            "join-read", "join-review",
            "incident-accept", "incident-join", "incident-leave", "incident-resolve",
            "dispatch-accept", "dispatch-decline",
            "bolo-cancel", "evidence-deposit", "evidence-return", "evidence-transfer",
            "evidence-destroy",
            "faq",
            "admin-dossier", "admin-promote", "admin-demote", "admin-suspend",
            "admin-fire", "admin-reinstate",
            "tool-npc-assign", "tool-npc-rename", "tool-npc-skin",
            "tool-npc-remove", "tool-npc-remove-confirm", "tool-npc-record",
            "tool-survey-stamp",
            "armory-buy", "armory-reserve",
            "duty-checkpoint",
            "trades-enroll",
            "delegation-mode", "delegation-window", "delegation-revoke",
            "parole-review", "parole-open", "parole-decide-paroled",
            "parole-decide-denied", "parole-decide-conditional",
            "parole-object", "parole-advocate-answer",
            "manhunt-calloff", "transfer-join", "transfer-pickup",
            "transfer-cancel", "bounty-cancel", "surrender");

    public enum RoleRoute { RECEPTIONIST, SECRETARY, JAILER, ARCHIVIST, TRAINER, RECRUITER, ARMORER, INSPECTOR, COMMANDER, UNKNOWN }

    public record ChatAction(String label, String actionId, String labelKey) {
        ChatAction(String label, String actionId) {
            this(label, actionId, null);
        }

        /** Command shape used by the surface; the actual token is player-bound. */
        String command() {
            return NPC_ACTION_COMMAND + "<token>";
        }

        String command(String token) {
            return NPC_ACTION_COMMAND + token;
        }
    }

    public record RoleSurface(RoleRoute route, String title, String guidance, List<ChatAction> actions) {
        String visibleText() {
            return title + " " + guidance + " "
                    + String.join(" ", actions.stream().map(ChatAction::label).toList());
        }
    }

    /**
     * Ordered surface result: {@code surface()} is the primary page (never more
     * than {@link #PRIMARY_CAP} actions, including the «Mai multe…» link),
     * {@code overflow()} holds the remaining reachable actions in order.
     */
    public record OrderedSurface(RoleSurface surface, List<ChatAction> overflow) {
        /** Every reachable content action in display order, navigation links excluded. */
        public List<ChatAction> contentActions() {
            var all = new java.util.ArrayList<ChatAction>();
            surface.actions().stream()
                    .filter(action -> !action.actionId().startsWith("more:"))
                    .forEach(all::add);
            all.addAll(overflow);
            return List.copyOf(all);
        }
    }

    /** Max actions on the primary surface page, including the «Mai multe…» link. */
    static final int PRIMARY_CAP = 6;
    private static final String FAQ_SPEC = "@faq";

    /**
     * Friendly item names for desk rows (armory offers, evidence
     * pieces). Registry ids not listed here degrade to a prettified path —
     * see {@link #itemLabel} — so configurable offers never print raw ids.
     */
    private static final Map<String, String> ITEM_LABELS = Map.ofEntries(
            Map.entry("straja:baton", Tr.n("service baton")),
            Map.entry("straja:whip", Tr.n("service whip")),
            Map.entry("straja:cuffs", Tr.n("handcuffs")),
            Map.entry("straja:cuff_key", Tr.n("cuff key")),
            Map.entry("straja:guard_uniform", Tr.n("guard uniform")),
            Map.entry("straja:iou_note", Tr.n("favor note")),
            Map.entry("straja:evidence_bag", Tr.n("evidence bag")),
            Map.entry("straja:confiscation_receipt", Tr.n("confiscation receipt")),
            Map.entry("straja:rope", Tr.n("rope")),
            Map.entry("straja:head_sack", Tr.n("head sack")),
            Map.entry("straja:lockpick", Tr.n("lockpick")),
            Map.entry("straja:crowbar", Tr.n("crowbar")),
            Map.entry("straja:bolt_cutters", Tr.n("bolt cutters")),
            Map.entry("straja:alarm_whistle", Tr.n("alarm whistle")),
            Map.entry("minecraft:iron_sword", Tr.n("iron sword")),
            Map.entry("minecraft:diamond_sword", Tr.n("diamond sword")),
            Map.entry("minecraft:diamond_chestplate", Tr.n("diamond chestplate")),
            Map.entry("minecraft:shield", Tr.n("shield")));

    /**
     * Registry id → player-facing noun: the mapped name, else the
     * id's path with underscores spaced. A name (no namespace) passes
     * through unchanged.
     */
    static String itemLabel(String itemId) {
        if (itemId == null || itemId.isBlank()) return Tr.t("item");
        String known = ITEM_LABELS.get(itemId.trim());
        if (known != null) return Tr.t(known);
        String path = itemId.trim();
        int separator = path.indexOf(':');
        if (separator >= 0 && separator < path.length() - 1) {
            path = path.substring(separator + 1);
        }
        return path.replace('_', ' ');
    }

    /** Ordering phases derived from the player's Straja state. */
    enum SurfacePhase { CIVIL, APPLICANT, MEMBER }

    public record ActionRef(String operation, String recordId) {}

    record InteractionPlan(RoleSurface surface, boolean executesRoleAction) {}

    private NpcPlayerSurface() {}

    public static RoleRoute routeFor(String roleId) {
        return switch (roleId == null ? "" : roleId) {
            case NpcRoles.RECEPTIONIST -> RoleRoute.RECEPTIONIST;
            case NpcRoles.SECRETARY -> RoleRoute.SECRETARY;
            case NpcRoles.JAILER -> RoleRoute.JAILER;
            case NpcRoles.ARCHIVIST -> RoleRoute.ARCHIVIST;
            // Recruiter remains a persisted/CLI alias for old worlds, but the
            // physical player-facing role is now the Instructor.
            case NpcRoles.TRAINER, NpcRoles.RECRUITER -> RoleRoute.TRAINER;
            case NpcRoles.ARMORER -> RoleRoute.ARMORER;
            case NpcRoles.INSPECTOR -> RoleRoute.INSPECTOR;
            case NpcRoles.COMMANDER -> RoleRoute.COMMANDER;
            default -> RoleRoute.UNKNOWN;
        };
    }

    static RoleSurface surfaceFor(String roleId) {
        return switch (routeFor(roleId)) {
            case RECEPTIONIST -> new RoleSurface(
                    RoleRoute.RECEPTIONIST,
                    Tr.t("Reception"),
                    Tr.t("Applications, fines, papers and rooms. The exam is at the Instructor."),
                    List.of(
                            new ChatAction(Tr.t("Apply to join"), "application-submit"),
                            new ChatAction(Tr.t("Trades: sign up"), "trades-list"),
                            new ChatAction(Tr.t("Trades: advancement"), "trades-promote"),
                            new ChatAction(Tr.t("Rules"), "rules"),
                            new ChatAction(Tr.t("Straja status"), "guard-status"),
                            new ChatAction(Tr.t("My fines"), "fine-list"),
                            new ChatAction(Tr.t("Issue my ID card"), "identity-request"),
                            new ChatAction(Tr.t("Check ID cards"), "identity-list"),
                            new ChatAction(Tr.t("My record"), "v2-personnel-status"),
                            new ChatAction(Tr.t("My promotion"), "v2-promotion-status"),
                            new ChatAction(Tr.t("My documents"), "v2-document-status"),
                            new ChatAction(Tr.t("Report an incident"), "incident-report"),
                            new ChatAction(Tr.t("My reputation"), "reputation-self"),
                            new ChatAction(Tr.t("Room status"), "room-status"),
                            new ChatAction(Tr.t("Declare native faction"), "faction-declare"),
                            faqEntry(RoleRoute.RECEPTIONIST)));
            case TRAINER -> new RoleSurface(
                    RoleRoute.TRAINER,
                    Tr.t("Instructor"),
                    Tr.t("The admission exam, training and promotions."),
                    List.of(
                            new ChatAction(Tr.t("Progress and points"), "training-progress"),
                            new ChatAction(Tr.t("Training manual"), "training-manual"),
                            new ChatAction(Tr.t("My promotion"), "v2-promotion-status"),
                            faqEntry(RoleRoute.TRAINER)));
            case RECRUITER -> surfaceFor(NpcRoles.TRAINER);
            case SECRETARY -> new RoleSurface(
                    RoleRoute.SECRETARY,
                    Tr.t("Secretary's office"),
                    Tr.t("Start and end your shift here and see your missions. Hold a book to get a copy."),
                    List.of(
                            new ChatAction(Tr.t("My missions"), "mission-list"),
                            new ChatAction(Tr.t("Order book"), "mission-carnet"),
                            new ChatAction(Tr.t("Duty status"), "guard-status"),
                            new ChatAction(Tr.t("My file"), "v2-personnel-status"),
                            new ChatAction(Tr.t("Active campaigns"), "v2-campaign-status"),
                            new ChatAction(Tr.t("Professional work"), "v2-professional-work"),
                            new ChatAction(Tr.t("Active incidents"), "incident-list"),
                            new ChatAction(Tr.t("Dispatch"), "dispatch-board"),
                            new ChatAction(Tr.t("Straja roster"), "duty-roster"),
                            new ChatAction(Tr.t("BOLOs"), "bolo-list"),
                            new ChatAction(Tr.t("Issue BOLO"), "bolo-create"),
                            faqEntry(RoleRoute.SECRETARY)));
            case JAILER -> new RoleSurface(
                    RoleRoute.JAILER,
                    Tr.t("Jail"),
                    Tr.t("Custody, sentences and handing over prisoners."),
                    List.of(
                            new ChatAction(Tr.t("Custody status"), "cuffs-status"),
                            new ChatAction(Tr.t("Sentence status"), "prison-status"),
                            new ChatAction(Tr.t("Hand the prisoner to the Jailer"), "arrest-handoff"),
                            new ChatAction(Tr.t("My arrest record"), "arrest-record"),
                            new ChatAction(Tr.t("Knockout status"), "downed-status"),
                            new ChatAction(Tr.t("Collect handcuffs"), "cuffs-item"),
                            faqEntry(RoleRoute.JAILER)));
            case ARCHIVIST -> new RoleSurface(
                    RoleRoute.ARCHIVIST,
                    Tr.t("Archive"),
                    Tr.t("I show you the folders you are allowed to read."),
                    List.of(new ChatAction(Tr.t("View folders"), "archive-list"),
                            new ChatAction(Tr.t("My documents"), "v2-document-status"),
                            new ChatAction(Tr.t("Evidence in custody"), "evidence-list"),
                            new ChatAction(Tr.t("Evidence on file"), "evidence-case-view"),
                            faqEntry(RoleRoute.ARCHIVIST)));
            case ARMORER -> new RoleSurface(
                    RoleRoute.ARMORER,
                    Tr.t("Armorer"),
                    Tr.t("Equipment for your rank, for coins or requisition points."),
                    List.of(
                            new ChatAction(Tr.t("View offers"), "armory-status"),
                            new ChatAction(Tr.t("My equipment ledger"), "v2-equipment-status"),
                            new ChatAction(Tr.t("Professional work"), "v2-professional-work"),
                            new ChatAction(Tr.t("Service kit"), "duty-kit"),
                            faqEntry(RoleRoute.ARMORER)));
            case INSPECTOR -> new RoleSurface(
                    RoleRoute.INSPECTOR,
                    Tr.t("Artifact inspector"),
                    Tr.t("I check the papers and artifacts you carry."),
                    List.of(
                            new ChatAction(Tr.t("Present my documents for inspection"), "inspect-documents"),
                            faqEntry(RoleRoute.INSPECTOR)));
            case COMMANDER -> new RoleSurface(
                    RoleRoute.COMMANDER,
                    Tr.t("Command"),
                    Tr.t("Join the unit, planned operations and their history."),
                    List.of(
                            new ChatAction(Tr.t("Unit status"), "army-status"),
                            new ChatAction(Tr.t("Operation history"), "army-history"),
                            faqEntry(RoleRoute.COMMANDER)));
            case UNKNOWN -> new RoleSurface(
                    RoleRoute.UNKNOWN,
                    "Straja",
                    Tr.t("This NPC has no Straja role configured."),
                    List.of());
        };
    }

    /** Pure interaction contract: opening an NPC only presents its surface. */
    static InteractionPlan interactionPlan(String roleId) {
        return new InteractionPlan(surfaceFor(roleId), false);
    }

    /**
     * Orders a role's surface around the player's current state: the next
     * meaningful actions lead, «Am o întrebare» stays within the first three
     * positions, and everything else stays reachable under «Mai multe…».
     * Pure and deterministic — same inputs always produce the same order.
     */
    static OrderedSurface orderedFor(String roleId, List<ChatAction> dynamicActions,
                                     NpcFaqSurface.Context context) {
        return orderedFor(roleId, dynamicActions, context, actionId -> false);
    }

    /** {@code hidden} names the rows of features an admin turned off; they appear nowhere. */
    static OrderedSurface orderedFor(String roleId, List<ChatAction> dynamicActions,
                                     NpcFaqSurface.Context context,
                                     java.util.function.Predicate<String> hidden) {
        RoleSurface base = surfaceFor(roleId);
        var present = new java.util.LinkedHashMap<String, ChatAction>();
        base.actions().forEach(action -> present.putIfAbsent(action.actionId(), action));
        var extras = dynamicActions == null ? List.<ChatAction>of() : dynamicActions;
        extras.forEach(action -> present.putIfAbsent(action.actionId(), action));
        present.keySet().removeIf(hidden);

        SurfacePhase phase = phaseFor(context);
        String faqId = faqEntry(base.route()).actionId();
        var seen = new java.util.HashSet<String>();
        var eligible = new java.util.ArrayList<ChatAction>();
        java.util.function.Consumer<ChatAction> push = action -> {
            if (action != null && !hidden.test(action.actionId())
                    && seen.add(action.actionId())) eligible.add(action);
        };
        // Open-window rows — a pending consent, muster, objection or exam —
        // always lead: burying them under «Mai multe…» costs the player the
        // window. Members and the jailer desk put every live row first
        // (custody is detention-driven, not membership-driven).
        extras.stream().filter(NpcPlayerSurface::isUrgent).forEach(push);
        boolean extrasLead = phase == SurfacePhase.MEMBER
                || base.route() == RoleRoute.JAILER;
        if (extrasLead) {
            extras.stream().filter(action -> !isUrgent(action)).forEach(push);
        }
        String routeKey = NpcFaqSurface.roleKey(base.route());
        for (String specId : orderSpec(base.route(), phase)) {
            String actionId = FAQ_SPEC.equals(specId) ? faqId : specId;
            push.accept(present.get(actionId));
        }
        if (!extrasLead) {
            extras.stream().filter(action -> !isUrgent(action)).forEach(push);
        }

        // Actions that do not fit the current state stay reachable, but only
        // under «Mai multe…» — nothing is removed outright.
        var deferred = new java.util.ArrayList<ChatAction>();
        present.values().forEach(action -> {
            if (!seen.contains(action.actionId())) deferred.add(action);
        });

        int faqIndex = indexOf(eligible, faqId);
        if (faqIndex > 2) eligible.add(2, eligible.remove(faqIndex));

        boolean needsMore = !deferred.isEmpty() || eligible.size() > PRIMARY_CAP;
        int contentCap = needsMore ? PRIMARY_CAP - 1 : PRIMARY_CAP;
        var primary = new java.util.ArrayList<>(
                eligible.subList(0, Math.min(contentCap, eligible.size())));
        var overflow = new java.util.ArrayList<ChatAction>();
        if (eligible.size() > contentCap) {
            overflow.addAll(eligible.subList(contentCap, eligible.size()));
        }
        overflow.addAll(deferred);
        if (!overflow.isEmpty()) {
            primary.add(new ChatAction(Tr.t("More…"), "more:" + routeKey, "straja.ui.more"));
        }
        var surface = new RoleSurface(base.route(), base.title(), base.guidance(), List.copyOf(primary));
        return new OrderedSurface(surface, List.copyOf(overflow));
    }

    static ChatAction backLink(String roleKey) {
        return new ChatAction(Tr.t("« Back"), "main:" + roleKey, "straja.ui.back");
    }

    static String roleIdFor(RoleRoute route) {
        return switch (route) {
            case RECEPTIONIST -> NpcRoles.RECEPTIONIST;
            case SECRETARY -> NpcRoles.SECRETARY;
            case JAILER -> NpcRoles.JAILER;
            case ARCHIVIST -> NpcRoles.ARCHIVIST;
            case TRAINER, RECRUITER -> NpcRoles.TRAINER;
            case ARMORER -> NpcRoles.ARMORER;
            case INSPECTOR -> NpcRoles.INSPECTOR;
            case COMMANDER -> NpcRoles.COMMANDER;
            case UNKNOWN -> "";
        };
    }

    private static SurfacePhase phaseFor(NpcFaqSurface.Context context) {
        if (context == null) return SurfacePhase.CIVIL;
        if (context.commissioner() || context.activeMember()) return SurfacePhase.MEMBER;
        if (context.memberRecord()) return SurfacePhase.APPLICANT;
        return SurfacePhase.CIVIL;
    }

    /**
     * Rows whose window is open right now: consent prompts, musters, exam and
     * objection windows, the current-shift checkpoint. They outrank both the
     * static order and the «Mai multe…» overflow in every phase.
     */
    private static final List<String> URGENT_PREFIXES = List.of(
            "custody-accept:", "custody-refuse:", "custody-release:",
            "parole-object:", "parole-advocate-answer:",
            "complaint-claim:", "complaint-join:", "complaint-leave:",
            "complaint-confirm:",
            "fine-pay:", "fine-refuse:", "fine-task-accept:",
            "mission-accept:", "mission-decline:", "mission-join:",
            "v2-mission-claim:",
            "incident-accept:", "incident-join:", "incident-leave:",
            "incident-resolve:",
            "dispatch-accept:", "dispatch-decline:",
            "duty-checkpoint:",
            "army-signup", "army-report", "army-leave-confirm",
            "recruit", "quiz-answer",
            "bribe-accept", "bribe-decline", "trade-accept", "trade-decline");

    static boolean isUrgent(ChatAction action) {
        if (action == null || action.actionId() == null) return false;
        for (String prefix : URGENT_PREFIXES) {
            if (action.actionId().startsWith(prefix)) return true;
        }
        return false;
    }

    private static int indexOf(List<ChatAction> actions, String actionId) {
        for (int i = 0; i < actions.size(); i++) {
            if (actions.get(i).actionId().equals(actionId)) return i;
        }
        return -1;
    }

    /**
     * Primary-page eligibility per route and phase. Unlisted actions are still
     * reachable — they drop to «Mai multe…» in declaration order. The "@faq"
     * placeholder resolves to the route's FAQ entry.
     */
    private static List<String> orderSpec(RoleRoute route, SurfacePhase phase) {
        boolean member = phase == SurfacePhase.MEMBER;
        return switch (route) {
            case RECEPTIONIST -> switch (phase) {
                case CIVIL -> List.of("application-submit", "rules", FAQ_SPEC,
                        "trades-list", "fine-list", "identity-request",
                        "trades-promote", "incident-report", "reputation-self");
                case APPLICANT -> List.of("rules", FAQ_SPEC, "trades-list",
                        "fine-list", "identity-request", "trades-promote",
                        "incident-report", "reputation-self");
                case MEMBER -> List.of("guard-status", FAQ_SPEC, "v2-personnel-status",
                        "v2-promotion-status", "v2-document-status", "room-status",
                        "reputation-self", "faction-declare", "identity-request",
                        "identity-list", "fine-list", "rules", "trades-list",
                        "trades-promote", "application-submit", "incident-report");
            };
            case SECRETARY -> member
                    ? List.of("guard-status", "mission-list", "mission-carnet", FAQ_SPEC,
                            "v2-personnel-status", "v2-campaign-status",
                            "v2-professional-work", "duty-roster", "incident-list",
                            "bolo-list", "bolo-create")
                    : List.of("mission-list", FAQ_SPEC, "incident-list");
            case TRAINER -> switch (phase) {
                case CIVIL -> List.of(FAQ_SPEC, "training-manual");
                case APPLICANT -> List.of("training-progress", FAQ_SPEC, "training-manual");
                case MEMBER -> List.of("training-progress", FAQ_SPEC,
                        "v2-promotion-status", "training-manual");
            };
            case RECRUITER -> orderSpec(RoleRoute.TRAINER, phase);
            // Custody actions are driven by detention state, not membership —
            // the same order serves every phase.
            case JAILER -> List.of("cuffs-status", "prison-status", FAQ_SPEC,
                    "arrest-handoff", "arrest-record", "downed-status", "cuffs-item");
            case ARCHIVIST -> member
                    ? List.of("archive-list", "v2-document-status", FAQ_SPEC,
                            "evidence-list", "evidence-case-view")
                    : List.of(FAQ_SPEC, "archive-list");
            case ARMORER -> member
                    ? List.of("armory-status", "v2-equipment-status", FAQ_SPEC,
                            "v2-professional-work", "duty-kit")
                    : List.of(FAQ_SPEC, "armory-status");
            case INSPECTOR -> List.of("inspect-documents", FAQ_SPEC);
            case COMMANDER -> List.of("army-status", FAQ_SPEC, "army-history");
            case UNKNOWN -> List.of();
        };
    }

    static ChatAction faqEntry(RoleRoute origin) {
        return NpcFaqSurface.entry(origin);
    }

    /** Builds an action only for a record ID that can be carried safely by a chat token. */
    static ChatAction recordAction(String label, String operation, String recordId) {
        return new ChatAction(label, parameterizedActionId(operation, recordId).orElseThrow(
                () -> new IllegalArgumentException("Invalid NPC record action: " + operation + ":" + recordId)));
    }

    static Optional<String> parameterizedActionId(String operation, String recordId) {
        String id = recordId == null ? "" : recordId.trim();
        // FUN-1: standing-order issue ops carry the queue name in the
        // operation ("delegation-order-<action>:<filter>") — dynamic but
        // bounded, so it joins the parameterized space by prefix.
        boolean known = PARAMETERIZED_ACTIONS.contains(operation)
                || (operation != null && operation.startsWith("delegation-order-")
                        && operation.length() <= 64);
        if (!known || !RECORD_ID.matcher(id).matches()) {
            return Optional.empty();
        }
        return Optional.of(operation + ":" + id);
    }

    /** Maps the trusted duty view to clickable actions; pure and state-free. */
    static List<ChatAction> dutyActions(
            com.dwurdy.straja.application.port.in.GuardDutyUseCase.DutyView view) {
        var actions = new java.util.ArrayList<ChatAction>();
        if (view == null) return List.of();
        if (view.canStart()) {
            actions.add(new ChatAction(Tr.t("Start duty"), "duty-start"));
        }
        if (view.checkpointId() != null && !view.checkpointId().isEmpty()) {
            parameterizedActionId("duty-checkpoint", view.checkpointId())
                    .ifPresent(id -> actions.add(new ChatAction(Tr.t("Activate checkpoint"), id)));
        }
        if (view.canStop()) {
            actions.add(new ChatAction(Tr.t("End duty"), "duty-stop"));
        }
        if (view.canStartWork()) {
            actions.add(new ChatAction(Tr.t("Start work shift"), "work-start"));
        }
        if (view.canClaimSalary()) {
            actions.add(new ChatAction(Tr.t("Collect salary"), "duty-salary"));
        }
        if (view.canViewCoins()) {
            actions.add(new ChatAction(Tr.t("Coins"), "duty-coins"));
        }
        if (view.canClaimFood()) {
            actions.add(new ChatAction(Tr.t("Service food"), "duty-food"));
        }
        if (view.canClaimKit()) {
            actions.add(new ChatAction(Tr.t("Service kit"), "duty-kit"));
        }
        if (view.canBeginResignation()) {
            actions.add(new ChatAction(Tr.t("Start resignation"), "resignation-start"));
        }
        if (view.canConfirmResignation()) {
            actions.add(new ChatAction(Tr.t("Confirm resignation"), "resignation-confirm"));
        }
        if (view.canCancelResignation()) {
            actions.add(new ChatAction(Tr.t("Cancel resignation"), "resignation-cancel"));
        }
        if (view.canRejoin()) {
            actions.add(new ChatAction(Tr.t("Return to Straja"), "rejoin"));
        }
        return List.copyOf(actions);
    }

    /** Maps the armory offer list to per-item buy actions; pure and state-free. */
    static List<ChatAction> armoryActions(
            List<com.dwurdy.straja.application.port.in.ArmoryUseCase.Offer> offers) {
        if (offers == null || offers.isEmpty()) return List.of();
        var actions = new java.util.ArrayList<ChatAction>();
        for (var offer : offers) {
            if (offer == null || offer.key() == null) continue;
            String label = offer.reserve()
                    ? Tr.t("Reserve %s× %s: %s requisition points", offer.count(),
                            itemLabel(offer.itemId()), offer.cost())
                    : Tr.t("Buy %s× %s: %s coins", offer.count(), itemLabel(offer.itemId()),
                            offer.cost());
            parameterizedActionId(offer.reserve() ? "armory-reserve" : "armory-buy", offer.key())
                    .ifPresent(id -> actions.add(new ChatAction(label, id)));
        }
        return List.copyOf(actions);
    }

    /** Maps the trusted trainer projection to clickable actions; pure and state-free. */
    static List<ChatAction> trainingActions(
            com.dwurdy.straja.application.port.in.GuardRecruitmentUseCase.TrainingView view) {
        if (view == null) return List.of();
        var actions = new java.util.ArrayList<ChatAction>();
        if (view.pendingModules() > 0) {
            actions.add(new ChatAction(Tr.t("Answer the module (form)"), "quiz-answer"));
        }
        if (view.canPromote()) {
            actions.add(new ChatAction(Tr.t("Request promotion"), "training-promote"));
        }
        return List.copyOf(actions);
    }

    /** Maps the trusted mission projection to clickable actions; pure and state-free. */
    static List<ChatAction> missionActions(
            List<com.dwurdy.straja.application.port.in.MissionRoleplayUseCase.AvailableAction> available) {
        if (available == null || available.isEmpty()) return List.of();
        var actions = new java.util.ArrayList<ChatAction>();
        for (var entry : available) {
            if (entry == null || entry.action() == null) continue;
            String id = entry.missionId() == null ? "" : entry.missionId();
            switch (entry.action()) {
                case GET_CARNET -> actions.add(new ChatAction(Tr.t("Order book"), "mission-carnet"));
                case DRAFT_WRITE -> actions.add(new ChatAction(Tr.t("Write a new order"), "mission-draft-write"));
                case DRAFT_STATUS -> actions.add(new ChatAction(Tr.t("Order status"), "mission-draft-status"));
                case DRAFT_SCOPE -> actions.add(new ChatAction(Tr.t("Order participants"), "mission-draft-scope"));
                case DRAFT_SIGN -> actions.add(new ChatAction(Tr.t("Sign the order"), "mission-draft-sign"));
                case DRAFT_PACKAGE -> actions.add(new ChatAction(Tr.t("Seal the order"), "mission-draft-package"));
                case TEMPLATE_LIST -> actions.add(new ChatAction(Tr.t("Mission templates"), "mission-template-list"));
                case ADJUST_BUDGET -> actions.add(new ChatAction(Tr.t("Adjust the order budget"), "mission-budget-adjust"));
                case ISSUE_TEMPLATE -> parameterizedActionId("mission-template-issue", id)
                        .ifPresent(a -> actions.add(new ChatAction(Tr.t("Order from template %s", id), a)));
                case JOIN -> parameterizedActionId("mission-join", id)
                        .ifPresent(a -> actions.add(new ChatAction(Tr.t("Join mission #%s", id), a)));
                case ACCEPT -> parameterizedActionId("mission-accept", id)
                        .ifPresent(a -> actions.add(new ChatAction(Tr.t("Accept mission #%s", id), a)));
                case DECLINE -> parameterizedActionId("mission-decline", id)
                        .ifPresent(a -> actions.add(new ChatAction(Tr.t("Decline mission #%s", id), a)));
                case REPORT -> parameterizedActionId("mission-report", id)
                        .ifPresent(a -> actions.add(new ChatAction(Tr.t("Report #%s", id), a)));
                case FAIL -> parameterizedActionId("mission-fail", id)
                        .ifPresent(a -> actions.add(new ChatAction(Tr.t("Give up mission #%s", id), a)));
                case COMPLETE -> parameterizedActionId("mission-complete", id)
                        .ifPresent(a -> actions.add(new ChatAction(Tr.t("Close mission #%s", id), a)));
                case CLAIM_REWARD -> parameterizedActionId("mission-reward", id)
                        .ifPresent(a -> actions.add(new ChatAction(Tr.t("Collect reward #%s", id), a)));
                case RECOVER_REWARD -> parameterizedActionId("mission-reward-recover", id)
                        .ifPresent(a -> actions.add(new ChatAction(Tr.t("Recover reward #%s", id), a)));
                case INVITE -> parameterizedActionId("mission-invite", id)
                        .ifPresent(a -> actions.add(new ChatAction(Tr.t("Assign a player to #%s", id), a)));
            }
        }
        return List.copyOf(actions);
    }

    /** Maps the trusted complaint projection to clickable actions; pure and state-free. */
    static List<ChatAction> complaintActions(
            List<com.dwurdy.straja.application.port.in.ComplaintRoleplayUseCase.AvailableAction> available,
            RoleRoute role) {
        if (available == null || available.isEmpty()) return List.of();
        var actions = new java.util.ArrayList<ChatAction>();
        for (var entry : available) {
            if (entry == null || entry.action() == null) continue;
            String id = entry.complaintId() == null ? "" : entry.complaintId();
            switch (entry.action()) {
                case SUBMIT -> {
                    if (role == RoleRoute.RECEPTIONIST) {
                        actions.add(new ChatAction(Tr.t("File a complaint"), "complaint-submit"));
                    }
                }
                case LIST -> {
                    if (role == RoleRoute.SECRETARY) {
                        actions.add(new ChatAction(Tr.t("Complaint register"), "complaint-list"));
                    }
                }
                case CLAIM -> {
                    if (role == RoleRoute.SECRETARY) {
                        parameterizedActionId("complaint-claim", id)
                                .ifPresent(a -> actions.add(new ChatAction(Tr.t("Take case %s", id), a)));
                    }
                }
                case JOIN -> {
                    if (role == RoleRoute.SECRETARY) {
                        parameterizedActionId("complaint-join", id)
                                .ifPresent(a -> actions.add(new ChatAction(Tr.t("Report in on case %s", id), a)));
                    }
                }
                case LEAVE -> {
                    if (role == RoleRoute.SECRETARY) {
                        parameterizedActionId("complaint-leave", id)
                                .ifPresent(a -> actions.add(new ChatAction(Tr.t("Leave case %s", id), a)));
                    }
                }
                case REPORT -> {
                    if (role == RoleRoute.SECRETARY) {
                        parameterizedActionId("complaint-report", id)
                                .ifPresent(a -> actions.add(new ChatAction(Tr.t("File the report for case %s", id), a)));
                    }
                }
                case CONFIRM -> {
                    if (role == RoleRoute.RECEPTIONIST) {
                        parameterizedActionId("complaint-confirm", id)
                                .ifPresent(a -> actions.add(new ChatAction(Tr.t("Confirm resolution of %s",
                                        id), a)));
                    }
                }
                case WITHDRAW -> {
                    if (role == RoleRoute.RECEPTIONIST) {
                        parameterizedActionId("complaint-withdraw", id)
                                .ifPresent(a -> actions.add(new ChatAction(Tr.t("Withdraw complaint %s", id), a)));
                    }
                }
                case REVIEW -> {
                    if (role == RoleRoute.SECRETARY) {
                        parameterizedActionId("complaint-review", id)
                                .ifPresent(a -> actions.add(new ChatAction(Tr.t("Review case %s", id), a)));
                    }
                }
            }
        }
        return List.copyOf(actions);
    }

    /** Maps the trusted fine projection to clickable actions; pure and state-free. */
    static List<ChatAction> fineActions(
            List<com.dwurdy.straja.application.port.in.FineRoleplayUseCase.AvailableAction> available,
            RoleRoute role) {
        if (available == null || available.isEmpty()) return List.of();
        var actions = new java.util.ArrayList<ChatAction>();
        for (var entry : available) {
            if (entry == null || entry.action() == null) continue;
            String id = entry.recordId() == null ? "" : entry.recordId();
            switch (entry.action()) {
                case DRAFT_WRITE -> {
                    if (role == RoleRoute.SECRETARY) {
                        actions.add(new ChatAction(Tr.t("Write a new fine"), "fine-draft-write"));
                    }
                }
                case DRAFT_STATUS -> {
                    if (role == RoleRoute.SECRETARY) {
                        actions.add(new ChatAction(Tr.t("Fine form"), "fine-draft-status"));
                    }
                }
                case PAY -> {
                    if (role == RoleRoute.RECEPTIONIST) {
                        parameterizedActionId("fine-pay", id)
                                .ifPresent(a -> actions.add(new ChatAction(Tr.t("Pay fine %s", id), a)));
                    }
                }
                case REFUSE -> {
                    if (role == RoleRoute.RECEPTIONIST) {
                        parameterizedActionId("fine-refuse", id)
                                .ifPresent(a -> actions.add(new ChatAction(Tr.t("Refuse to pay %s", id), a)));
                    }
                }
                case APPEAL -> {
                    if (role == RoleRoute.RECEPTIONIST) {
                        parameterizedActionId("fine-appeal", id)
                                .ifPresent(a -> actions.add(new ChatAction(Tr.t("Contest fine %s", id), a)));
                    }
                }
                case LIST_APPEALS -> {
                    if (role == RoleRoute.RECEPTIONIST) {
                        actions.add(new ChatAction(Tr.t("Pending appeals"), "fine-appeal-list"));
                    }
                }
                case REVIEW_APPEAL -> {
                    if (role == RoleRoute.RECEPTIONIST) {
                        parameterizedActionId("fine-appeal-review", id)
                                .ifPresent(a -> actions.add(new ChatAction(Tr.t("Decide appeal %s", id), a)));
                    }
                }
                case LIST_TASKS -> {
                    if (role == RoleRoute.SECRETARY) {
                        actions.add(new ChatAction(Tr.t("Fine missions"), "fine-task-list"));
                    }
                }
                case ACCEPT_TASK -> {
                    if (role == RoleRoute.SECRETARY) {
                        parameterizedActionId("fine-task-accept", id)
                                .ifPresent(a -> actions.add(new ChatAction(Tr.t("Take mission %s", id), a)));
                    }
                }
                case COMPLETE_TASK -> {
                    if (role == RoleRoute.SECRETARY) {
                        parameterizedActionId("fine-task-complete", id)
                                .ifPresent(a -> actions.add(new ChatAction(Tr.t("Complete mission %s", id), a)));
                    }
                }
                case ARREST_TASK -> {
                    if (role == RoleRoute.SECRETARY) {
                        parameterizedActionId("fine-task-arrest", id)
                                .ifPresent(a -> actions.add(new ChatAction(Tr.t("Carry out arrest %s", id), a)));
                    }
                }
                case CLAIM_TASK_REWARD -> {
                    if (role == RoleRoute.SECRETARY) {
                        parameterizedActionId("fine-task-reward", id)
                                .ifPresent(a -> actions.add(new ChatAction(Tr.t("Collect reward %s", id), a)));
                    }
                }
                case HEARING_WARRANT -> {
                    if (role == RoleRoute.SECRETARY) {
                        actions.add(new ChatAction(Tr.t("Hearing warrant"), "fine-warrant"));
                    }
                }
            }
        }
        return List.copyOf(actions);
    }

    /**
     * Maps the trusted custody projection to clickable actions; pure and
     * state-free. {@code subjectName} resolves a release target's raw record
     * id (a stored uuid) to a display name so the row reads «Eliberează pe
     * Vlad» instead of a bare identifier; unresolvable ids pass through.
     */
    static List<ChatAction> custodyActions(
            List<com.dwurdy.straja.application.port.in.CustodyRoleplayUseCase.AvailableAction> available,
            java.util.function.Function<String, String> subjectName) {
        if (available == null || available.isEmpty()) return List.of();
        var actions = new java.util.ArrayList<ChatAction>();
        var releaseTargets = new java.util.HashSet<String>();
        for (var entry : available) {
            if (entry == null || entry.action() == null) continue;
            String id = entry.recordId() == null ? "" : entry.recordId();
            switch (entry.action()) {
                case ACCEPT_REQUEST -> parameterizedActionId("custody-accept", id)
                        .ifPresent(a -> actions.add(new ChatAction(Tr.t("Accept request %s", id), a)));
                case REFUSE_REQUEST -> parameterizedActionId("custody-refuse", id)
                        .ifPresent(a -> actions.add(new ChatAction(Tr.t("Refuse request %s", id), a)));
                case RELEASE_TARGET -> {
                    if (releaseTargets.add(id)) {
                        String name = subjectName == null ? id : subjectName.apply(id);
                        String label = name == null || name.isBlank() || name.equals(id)
                                ? Tr.t("Release %s", id)
                                : Tr.t("Release %s", name);
                        parameterizedActionId("custody-release", id)
                                .ifPresent(a -> actions.add(new ChatAction(label, a)));
                    }
                }
                case REMOVE_HEAD_SACK -> actions.add(
                        new ChatAction(Tr.t("Take off the Head Sack"), "custody-remove-head-sack"));
                case WAKE_DOWNED -> actions.add(
                        new ChatAction(Tr.t("Wake up"), "custody-wake-downed"));
                case GIVE_CUFFS -> actions.add(
                        new ChatAction(Tr.t("Collect handcuffs"), "cuffs-item"));
            }
        }
        return List.copyOf(actions);
    }

    /**
     * Jailer-desk parole rows: filing verbs for an eligible prisoner, the
     * advocate row once a case is pending, the bail row while a CONDITIONAL
     * offer is open, and the parolee check-in. Officers also get the docket —
     * the institution rows render for whoever the desk belongs to, never by
     * hiding the surface itself.
     */
    static List<ChatAction> paroleActions(
            com.dwurdy.straja.application.port.in.ParoleUseCase.ParoleSurface surface,
            boolean officer) {
        if (surface == null) return List.of();
        var actions = new java.util.ArrayList<ChatAction>();
        if (surface.prisoner() || surface.parolee()
                || !surface.pendingId().isEmpty() || !surface.conditionalId().isEmpty()) {
            actions.add(new ChatAction(Tr.t("Release status"), "parole-status"));
        }
        if (surface.prisoner() && surface.eligible()
                && surface.pendingId().isEmpty() && surface.conditionalId().isEmpty()) {
            actions.add(new ChatAction(Tr.t("Request parole"), "parole-file"));
            actions.add(new ChatAction(Tr.t("Contest the sentence"), "parole-appeal"));
        }
        if (!surface.pendingId().isEmpty()
                && !"AGREED".equals(surface.advocateStatus())) {
            actions.add(new ChatAction(Tr.t("Name an advocate"), "parole-advocate"));
        }
        if (!surface.conditionalId().isEmpty()) {
            actions.add(new ChatAction(Tr.t("Pay bail (%s credits)", surface.bailAmount()), "parole-settle"));
        }
        if (surface.parolee()) {
            actions.add(new ChatAction(Tr.t("Report in (check-in)"), "parole-checkin"));
        }
        if (officer) {
            actions.add(new ChatAction(Tr.t("Release cases"), "parole-docket"));
        }
        return List.copyOf(actions);
    }

    /**
     * Receptionist parole rows: a victim's open objection windows and a
     * pending advocacy ask — the two civil seats the parole loop touches.
     */
    static List<ChatAction> paroleCivilActions(
            List<String> openObjections, String advocacyAsk) {
        var actions = new java.util.ArrayList<ChatAction>();
        if (openObjections != null) {
            for (String hearingId : openObjections) {
                parameterizedActionId("parole-object", hearingId)
                        .ifPresent(a -> actions.add(new ChatAction(
                                Tr.t("Object to release %s", hearingId), a)));
            }
        }
        if (advocacyAsk != null && !advocacyAsk.isBlank()) {
            parameterizedActionId("parole-advocate-answer", "accept")
                    .ifPresent(a -> actions.add(new ChatAction(
                            Tr.t("Accept the defense of %s", advocacyAsk), a)));
            parameterizedActionId("parole-advocate-answer", "decline")
                    .ifPresent(a -> actions.add(new ChatAction(
                            Tr.t("Refuse the defense of %s", advocacyAsk), a)));
        }
        return List.copyOf(actions);
    }

    /**
     * The prisoner's own loop at the jailer desk — the repeated work of a
     * sentence (jobs, camp status, market trades, IOUs, bribe, debt, bail)
     * rides rows instead of typed commands. {@code inCell} mirrors the
     * bribe verb's custody gate; {@code bountied} gates surrender; every
     * click still revalidates inside its service.
     */
    static List<ChatAction> prisonLoopActions(boolean prisoner, boolean inCell,
                                              boolean inCamp, boolean bountied) {
        if (!prisoner) return List.of();
        var actions = new java.util.ArrayList<ChatAction>();
        actions.add(new ChatAction(Tr.t("Your work: quotas and pay"), "job-status"));
        if (inCamp) {
            actions.add(new ChatAction(Tr.t("Labor camp status"), "camp-status"));
        }
        actions.add(new ChatAction(Tr.t("Offer a trade"), "trade-offer"));
        actions.add(new ChatAction(Tr.t("Sign an IOU"), "iou-issue"));
        if (inCell) {
            actions.add(new ChatAction(Tr.t("Offer the guard a bribe"), "bribe-offer"));
        }
        actions.add(new ChatAction(Tr.t("Your debts"), "debt-status"));
        actions.add(new ChatAction(Tr.t("Pay off some debt"), "debt-pay"));
        actions.add(new ChatAction(Tr.t("Pay your bail"), "bail-pay"));
        if (bountied) {
            actions.add(new ChatAction(Tr.t("Surrender (the bounty is active)"), "surrender"));
        }
        return List.copyOf(actions);
    }

    /**
     * The detention-shift verbs a jailer works with — cell search, the hunt,
     * transfer and bounty boards, posting and inspecting. {@code senior}
     * gates the posting row (Inspector+ / Comisar, same bar the service sets).
     */
    static List<ChatAction> guardCustodyActions(boolean onDuty, boolean senior) {
        if (!onDuty) return List.of();
        var actions = new java.util.ArrayList<ChatAction>();
        actions.add(new ChatAction(Tr.t("Search the cell"), "cell-search"));
        actions.add(new ChatAction(Tr.t("Manhunt board"), "manhunt-board"));
        actions.add(new ChatAction(Tr.t("Transfer board"), "transfer-board"));
        actions.add(new ChatAction(Tr.t("Bounty board"), "bounty-board"));
        if (senior) {
            actions.add(new ChatAction(Tr.t("Post a bounty"), "bounty-post"));
        }
        actions.add(new ChatAction(Tr.t("Check a player's documents"), "inspect-player"));
        return List.copyOf(actions);
    }

    /** Room release appears only while the player holds a room or waitlist spot. */
    static List<ChatAction> roomActions(boolean canRelease) {
        return canRelease
                ? List.of(new ChatAction(Tr.t("Give up the room / leave the waitlist"), "room-release"))
                : List.of();
    }

    /** Maps the trusted archive projection to clickable actions; pure and state-free. */
    static List<ChatAction> archiveActions(
            List<com.dwurdy.straja.application.port.in.ArchiveRoleplayUseCase.AvailableAction> available) {
        if (available == null || available.isEmpty()) return List.of();
        var actions = new java.util.ArrayList<ChatAction>();
        for (var entry : available) {
            if (entry == null || entry.action() == null) continue;
            String id = entry.recordId() == null ? "" : entry.recordId();
            switch (entry.action()) {
                case LIST -> actions.add(new ChatAction(Tr.t("View folders"), "archive-list"));
                case CREATE_FOLDER -> actions.add(
                        new ChatAction(Tr.t("New folder"), "archive-folder-create"));
                case READ_FOLDER -> parameterizedActionId("archive-folder-read", id)
                        .ifPresent(a -> actions.add(new ChatAction(Tr.t("Read folder %s", id), a)));
                case ISSUE_FOLDER -> parameterizedActionId("archive-folder-issue", id)
                        .ifPresent(a -> actions.add(new ChatAction(Tr.t("Issue folder %s", id), a)));
                case NEW_SHEET -> parameterizedActionId("archive-sheet-new", id)
                        .ifPresent(a -> actions.add(new ChatAction(Tr.t("New sheet in %s", id), a)));
                case READ_SHEET -> parameterizedActionId("archive-sheet-read", id)
                        .ifPresent(a -> actions.add(new ChatAction(Tr.t("Read sheet %s", id), a)));
                case EDIT_SHEET -> parameterizedActionId("archive-sheet-edit", id)
                        .ifPresent(a -> actions.add(new ChatAction(Tr.t("Edit sheet %s", id), a)));
                case SET_RECIPIENTS -> parameterizedActionId("archive-recipients", id)
                        .ifPresent(a -> actions.add(new ChatAction(Tr.t("Recipients for %s", id), a)));
                case SUBMIT_SHEET -> parameterizedActionId("archive-sheet-submit", id)
                        .ifPresent(a -> actions.add(new ChatAction(Tr.t("Send %s for signing", id), a)));
                case SIGN_SHEET -> parameterizedActionId("archive-sheet-sign", id)
                        .ifPresent(a -> actions.add(new ChatAction(Tr.t("Sign document %s", id), a)));
                case COPY_SHEET -> parameterizedActionId("archive-sheet-copy", id)
                        .ifPresent(a -> actions.add(new ChatAction(Tr.t("Carbon copy of document %s", id), a)));
                case PACK_ENVELOPE -> parameterizedActionId("archive-sheet-envelope", id)
                        .ifPresent(a -> actions.add(new ChatAction(Tr.t("Official envelope for %s", id), a)));
                case ISSUE_DOCUMENT -> parameterizedActionId("archive-sheet-issue", id)
                        .ifPresent(a -> actions.add(new ChatAction(Tr.t("Issue document %s", id), a)));
                case REVOKE_SHEET -> parameterizedActionId("archive-sheet-revoke", id)
                        .ifPresent(a -> actions.add(new ChatAction(Tr.t("Revoke document %s", id), a)));
            }
        }
        return List.copyOf(actions);
    }

    /** Maps the trusted report projection to clickable actions; pure and state-free. */
    static List<ChatAction> reportActions(
            List<com.dwurdy.straja.application.port.in.ReportUseCase.AvailableAction> available,
            RoleRoute role) {
        if (available == null || available.isEmpty() || role != RoleRoute.SECRETARY) return List.of();
        var actions = new java.util.ArrayList<ChatAction>();
        for (var entry : available) {
            if (entry == null || entry.action() == null) continue;
            String id = entry.reportId() == null ? "" : entry.reportId();
            switch (entry.action()) {
                case SUBMIT -> actions.add(new ChatAction(Tr.t("File an activity report"), "report-submit"));
                case STATUS -> actions.add(new ChatAction(Tr.t("My report"), "report-status"));
                case REVIEW_LIST -> actions.add(new ChatAction(Tr.t("Pending reports"), "report-review-list"));
                case REVIEW -> parameterizedActionId("report-review", id)
                        .ifPresent(a -> actions.add(new ChatAction(Tr.t("Review report %s", id), a)));
            }
        }
        return List.copyOf(actions);
    }

    /** Maps the trusted audience projection to clickable actions; pure and state-free. */
    static List<ChatAction> audienceActions(
            List<com.dwurdy.straja.application.port.in.AudienceUseCase.AvailableAction> available,
            RoleRoute role) {
        if (available == null || available.isEmpty() || role != RoleRoute.SECRETARY) return List.of();
        var actions = new java.util.ArrayList<ChatAction>();
        for (var entry : available) {
            if (entry == null || entry.action() == null) continue;
            String id = entry.requestId() == null ? "" : entry.requestId();
            switch (entry.action()) {
                case REQUEST -> actions.add(new ChatAction(Tr.t("Ask for an audience with the Commissioner"), "audience-request"));
                case STATUS -> actions.add(new ChatAction(Tr.t("My audience request"), "audience-status"));
                case REVIEW_LIST -> actions.add(new ChatAction(Tr.t("Audience requests"), "audience-review-list"));
                case REVIEW -> parameterizedActionId("audience-review", id)
                        .ifPresent(a -> actions.add(new ChatAction(Tr.t("Decide request %s", id), a)));
            }
        }
        return List.copyOf(actions);
    }

    /**
     * Promotion petitions for the chat surface: the member's own "Cere
     * avansarea" plus one read/decide pair per pending petition (reviewers
     * only — callers pass an empty list for anyone else).
     */
    static List<ChatAction> petitionActions(
            java.util.Optional<com.dwurdy.straja.domain.model.CareerGrade> petitionTarget,
            List<com.dwurdy.straja.domain.model.PromotionApplication> petitions,
            java.util.function.Function<com.dwurdy.straja.domain.model.CareerGrade, String> gradeName,
            java.util.function.Function<String, String> subjectName) {
        var actions = new java.util.ArrayList<ChatAction>();
        petitionTarget.ifPresent(target -> actions.add(new ChatAction(
                Tr.t("Request promotion to %s", gradeName.apply(target)), "petition-request")));
        if (petitions != null) {
            for (var application : petitions) {
                if (application == null) continue;
                String name = subjectName.apply(application.subjectUuid);
                parameterizedActionId("petition-read", application.applicationId)
                        .ifPresent(id -> actions.add(new ChatAction(
                                Tr.t("Read %s (%s)", application.applicationId, name), id)));
                parameterizedActionId("petition-review", application.applicationId)
                        .ifPresent(id -> actions.add(new ChatAction(
                                Tr.t("Decide %s → %s", application.applicationId,
                                        gradeName.apply(application.targetGrade)), id)));
            }
        }
        return List.copyOf(actions);
    }

    /**
     * Work petitions for the chat surface: one read/decide pair per pending
     * join request (reviewers only — callers pass an empty list for anyone
     * else).
     */
    static List<ChatAction> joinActions(
            List<com.dwurdy.straja.domain.model.JoinRequest> requests,
            java.util.function.Function<String, String> subjectName) {
        if (requests == null || requests.isEmpty()) return List.of();
        var actions = new java.util.ArrayList<ChatAction>();
        for (var request : requests) {
            if (request == null) continue;
            String name = subjectName.apply(request.subjectUuid);
            parameterizedActionId("join-read", request.requestId)
                    .ifPresent(id -> actions.add(new ChatAction(
                            Tr.t("Read request %s (%s)", request.requestId, name), id)));
            parameterizedActionId("join-review", request.requestId)
                    .ifPresent(id -> actions.add(new ChatAction(
                            Tr.t("Decide %s: %s", request.requestId,
                                    request.profession.toLowerCase(java.util.Locale.ROOT)), id)));
        }
        return List.copyOf(actions);
    }

    static List<ChatAction> incidentActions(
            List<com.dwurdy.straja.application.port.in.RoleplayExpansionUseCase.IncidentView> incidents) {
        if (incidents == null || incidents.isEmpty()) return List.of();
        var actions = new java.util.ArrayList<ChatAction>();
        for (var incident : incidents) {
            if (incident == null) continue;
            if ("OPEN".equals(incident.status())) {
                parameterizedActionId("incident-accept", incident.id())
                        .ifPresent(id -> actions.add(new ChatAction(Tr.t("Take %s", incident.id()), id)));
            }
            parameterizedActionId("incident-join", incident.id())
                    .ifPresent(id -> actions.add(new ChatAction(Tr.t("Support %s", incident.id()), id)));
            parameterizedActionId("incident-resolve", incident.id())
                    .ifPresent(id -> actions.add(new ChatAction(Tr.t("Close %s", incident.id()), id)));
        }
        return List.copyOf(actions);
    }

    static List<ChatAction> boloActions(
            List<com.dwurdy.straja.application.port.in.RoleplayExpansionUseCase.BoloView> bolos) {
        if (bolos == null || bolos.isEmpty()) return List.of();
        var actions = new java.util.ArrayList<ChatAction>();
        for (var bolo : bolos) {
            if (bolo == null) continue;
            parameterizedActionId("bolo-cancel", bolo.id())
                    .ifPresent(id -> actions.add(new ChatAction(Tr.t("Cancel %s", bolo.id()), id)));
        }
        return List.copyOf(actions);
    }

    static List<ChatAction> evidenceActions(
            List<com.dwurdy.straja.domain.model.EvidenceRecord> records) {
        if (records == null || records.isEmpty()) return List.of();
        var actions = new java.util.ArrayList<ChatAction>();
        for (var record : records) {
            if (record == null) continue;
            boolean inCustody = record.status
                    == com.dwurdy.straja.domain.model.EvidenceStatus.IN_GUARD_CUSTODY;
            boolean deposited = record.status
                    == com.dwurdy.straja.domain.model.EvidenceStatus.DEPOSITED;
            if (inCustody) {
                parameterizedActionId("evidence-deposit", record.id)
                        .ifPresent(id -> actions.add(new ChatAction(
                                Tr.t("Submit evidence %s%s", record.id, evidenceSuffix(record)), id)));
            } else if (deposited) {
                parameterizedActionId("evidence-return", record.id)
                        .ifPresent(id -> actions.add(new ChatAction(
                                Tr.t("Return %s%s%s", record.id, evidenceOwner(record),
                                        evidenceSuffix(record)), id)));
            }
            if (inCustody || deposited) {
                parameterizedActionId("evidence-transfer", record.id)
                        .ifPresent(id -> actions.add(new ChatAction(
                                Tr.t("Transfer %s%s", record.id, evidenceSuffix(record)), id)));
                parameterizedActionId("evidence-destroy", record.id)
                        .ifPresent(id -> actions.add(new ChatAction(
                                Tr.t("Destroy %s%s", record.id, evidenceSuffix(record)), id)));
            }
        }
        return List.copyOf(actions);
    }

    /** « — 3× sabie de fier» so a desk row says what the evidence piece is. */
    private static String evidenceSuffix(
            com.dwurdy.straja.domain.model.EvidenceRecord record) {
        String raw = record.itemName != null && !record.itemName.isBlank()
                ? record.itemName : record.itemId;
        if (raw == null || raw.isBlank()) return "";
        return " — " + (record.amount > 1 ? record.amount + "× " : "")
                + itemLabel(raw);
    }

    /** « către Vlad» names the return row's owner; empty when unknown. */
    private static String evidenceOwner(
            com.dwurdy.straja.domain.model.EvidenceRecord record) {
        return record.sourcePlayerName == null || record.sourcePlayerName.isBlank()
                ? "" : Tr.t(" to %s", record.sourcePlayerName);
    }

    /** §14 Comisar admin actions on the Secretary surface. */
    static List<ChatAction> adminActions(
            List<com.dwurdy.straja.application.port.in.AdminRoleplayUseCase.AvailableAction> available) {
        if (available == null || available.isEmpty()) return List.of();
        var actions = new java.util.ArrayList<ChatAction>();
        for (var entry : available) {
            if (entry == null || entry.action() == null) continue;
            String id = entry.memberId() == null ? "" : entry.memberId();
            String name = entry.memberName() == null ? "" : entry.memberName();
            switch (entry.action()) {
                case PERSONNEL -> actions.add(new ChatAction(Tr.t("Straja personnel"), "admin-personnel"));
                case ROSTER_ACTIVE -> actions.add(new ChatAction(Tr.t("On duty now"), "admin-roster"));
                case AUTHORIZE -> actions.add(new ChatAction(Tr.t("Direct authorization"), "admin-authorize"));
                case DOSSIER -> parameterizedActionId("admin-dossier", id)
                        .ifPresent(a -> actions.add(new ChatAction(Tr.t("File: %s", name), a)));
                case PROMOTE -> parameterizedActionId("admin-promote", id)
                        .ifPresent(a -> actions.add(new ChatAction(Tr.t("Promote %s", name), a)));
                case DEMOTE -> parameterizedActionId("admin-demote", id)
                        .ifPresent(a -> actions.add(new ChatAction(Tr.t("Demote %s", name), a)));
                case SUSPEND -> parameterizedActionId("admin-suspend", id)
                        .ifPresent(a -> actions.add(new ChatAction(Tr.t("Suspend %s", name), a)));
                case FIRE -> parameterizedActionId("admin-fire", id)
                        .ifPresent(a -> actions.add(new ChatAction(Tr.t("Dismiss %s", name), a)));
                case REINSTATE -> parameterizedActionId("admin-reinstate", id)
                        .ifPresent(a -> actions.add(new ChatAction(Tr.t("Reinstate %s", name), a)));
                case POLICIES -> actions.add(new ChatAction(Tr.t("Live rules (YAML)"), "admin-policies"));
                case POLICY_SET -> actions.add(new ChatAction(Tr.t("Change a rule"), "admin-policy-set"));
                case EMERGENCY_STATUS -> actions.add(new ChatAction(Tr.t("State of emergency"), "admin-emergency-status"));
                case EMERGENCY_ALERT -> actions.add(new ChatAction(Tr.t("Emergency alert"), "admin-emergency-alert"));
                case EMERGENCY_START -> actions.add(new ChatAction(Tr.t("Activate the state of emergency"), "admin-emergency-start"));
                case EMERGENCY_END -> actions.add(new ChatAction(Tr.t("End the state of emergency"), "admin-emergency-end"));
            }
        }
        return List.copyOf(actions);
    }

    /**
     * FUN-1 parity: renders the delegation console on the native surface the
     * same way {@code NpcSecretarySurfaceService.addDelegation} projects it
     * for bound NPCs. The service itself gates the view — viewers without
     * delegation authority get an empty {@code SurfaceView}, so this emits
     * nothing for them. Digest rows reuse each queue's native review action
     * (the digest batches the queues; it never invents a parallel form).
     */
    static List<ChatAction> delegationActions(
            com.dwurdy.straja.application.port.in.DelegationUseCase.SurfaceView view) {
        if (view == null || (view.digest().isEmpty() && view.policies().isEmpty())) {
            return List.of();
        }
        var actions = new java.util.ArrayList<ChatAction>();
        actions.add(new ChatAction(
                Tr.t("The institution decides: %s pending · decision log", view.digest().size()),
                "delegation-ledger"));
        if (view.digest() != null) {
            for (var entry : view.digest()) {
                if (entry == null || entry.reviewActionId() == null) continue;
                String queue = entry.action() == null ? "?" : entry.action().displayName();
                actions.add(new ChatAction(
                        "◈ " + queue + " " + entry.requestId()
                                + " — " + bounded(entry.subjectName(), 30),
                        entry.reviewActionId()));
            }
        }
        if (view.policies() == null) return List.copyOf(actions);
        for (var policy : view.policies()) {
            if (policy == null || policy.action() == null) continue;
            var queue = policy.action();
            parameterizedActionId("delegation-mode", queue.name())
                    .ifPresent(id -> actions.add(new ChatAction(
                            "⚙ " + queue.displayName() + ": "
                                    + delegationModeLabel(policy), id)));
            if (policy.mode() == com.dwurdy.straja.domain.model.DelegationMode.STANDING_ORDER) {
                int options = 0;
                if (view.orderOptions() != null) {
                    for (var option : view.orderOptions()) {
                        if (option == null || !queue.name().equals(option.action())) continue;
                        if (++options > 6) break;
                        parameterizedActionId("delegation-order-"
                                        + queue.name().toLowerCase(java.util.Locale.ROOT),
                                        option.filter())
                                .ifPresent(id -> actions.add(new ChatAction(
                                        Tr.t("+ order: %s", bounded(option.label(), 60)), id)));
                    }
                }
                if (policy.orders() != null) {
                    for (var order : policy.orders()) {
                        if (order == null || !order.active()) continue;
                        parameterizedActionId("delegation-revoke", order.orderId())
                                .ifPresent(id -> actions.add(new ChatAction(
                                        Tr.t("− withdraw order %s (%s)", order.orderId(), order.filter()), id)));
                    }
                }
            }
            if (policy.mode() == com.dwurdy.straja.domain.model.DelegationMode.TIMEOUT) {
                parameterizedActionId("delegation-window", queue.name())
                        .ifPresent(id -> actions.add(new ChatAction(
                                Tr.t("window %sh: press to change",
                                        (policy.timeoutMillis() / 3_600_000L)), id)));
            }
        }
        return List.copyOf(actions);
    }

    private static String delegationModeLabel(
            com.dwurdy.straja.application.port.in.DelegationUseCase.PolicyView policy) {
        return switch (policy.mode()) {
            case MANUAL -> Tr.t("manual: a person decides");
            case DIGEST -> Tr.t("digest: signed in bulk");
            case STANDING_ORDER -> Tr.t("standing order: resolves itself");
            case TIMEOUT -> Tr.t("presumed after %sh", (policy.timeoutMillis() / 3_600_000L));
        };
    }

    private static String bounded(String value, int maxLength) {
        if (value == null) return "";
        return value.length() <= maxLength ? value : value.substring(0, maxLength - 3) + "...";
    }

    public static Optional<ActionRef> parseActionId(String actionId) {
        if (actionId == null) return Optional.empty();
        int separator = actionId.indexOf(':');
        if (separator <= 0 || separator == actionId.length() - 1
                || actionId.indexOf(':', separator + 1) >= 0) return Optional.empty();
        String operation = actionId.substring(0, separator);
        String recordId = actionId.substring(separator + 1);
        return parameterizedActionId(operation, recordId).map(ignored -> new ActionRef(operation, recordId));
    }
}
