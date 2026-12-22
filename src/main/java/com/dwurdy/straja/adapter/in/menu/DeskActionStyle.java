package com.dwurdy.straja.adapter.in.menu;

import com.dwurdy.straja.adapter.in.npc.NpcFaqSurface;
import com.dwurdy.straja.adapter.out.theme.GuiTheme;
import com.dwurdy.straja.domain.model.Tr;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Action-id → icon/lore defaults for desk-menu buttons, seeded from
 * {@link GuiTheme} role-icon fallbacks. Vanilla item ids keep every button
 * renderable on unmodded clients; unknown ids fall back to paper and generic
 * lore — nothing here throws. Pure — no Minecraft imports.
 */
public final class DeskActionStyle {
    private DeskActionStyle() {}

    /** Exact action-id → icon overrides (statuses, forms, hand-outs). */
    private static final Map<String, String> ITEM_BY_ID = Map.ofEntries(
            Map.entry("rules", "minecraft:book"),
            Map.entry("guard-status", "straja:guard_uniform"),
            Map.entry("v2-personnel-status", "straja:identity_card"),
            Map.entry("v2-promotion-status", "straja:seal_stamp"),
            Map.entry("v2-document-status", "straja:official_document"),
            Map.entry("v2-equipment-status", "straja:baton"),
            Map.entry("v2-campaign-status", "straja:order_book"),
            Map.entry("v2-professional-work", "straja:carbon_paper"),
            Map.entry("application-submit", "straja:official_document"),
            Map.entry("recruit", "minecraft:writable_book"),
            Map.entry("quiz-answer", "minecraft:writable_book"),
            Map.entry("training-progress", "straja:training_manual"),
            Map.entry("training-promote", "straja:seal_stamp"),
            Map.entry("training-manual", "straja:training_manual"),
            Map.entry("trades-list", "minecraft:book"),
            Map.entry("trades-promote", "straja:seal_stamp"),
            Map.entry("faction-declare", "straja:carbon_paper"),
            Map.entry("incident-report", "straja:alarm_whistle"),
            Map.entry("incident-list", "straja:alarm_whistle"),
            Map.entry("dispatch-board", "straja:alarm_whistle"),
            Map.entry("duty-roster", "minecraft:paper"),
            Map.entry("bolo-list", "straja:fine_notice"),
            Map.entry("bolo-create", "straja:carbon_paper"),
            Map.entry("reputation-self", "minecraft:paper"),
            Map.entry("reputation-view", "straja:carbon_paper"),
            Map.entry("reputation-correction", "straja:carbon_paper"),
            Map.entry("arrest-record", "straja:archive_folder"),
            Map.entry("arrest-record-admin", "straja:archive_folder"),
            Map.entry("arrest-handoff", "straja:cuffs"),
            Map.entry("evidence-list", "straja:evidence_bag"),
            Map.entry("evidence-case-view", "straja:evidence_bag"),
            Map.entry("duty-start", "minecraft:arrow"),
            Map.entry("duty-stop", "minecraft:arrow"),
            Map.entry("work-start", "minecraft:arrow"),
            Map.entry("duty-salary", "minecraft:gold_ingot"),
            Map.entry("duty-coins", "minecraft:gold_ingot"),
            Map.entry("duty-food", "minecraft:bread"),
            Map.entry("duty-kit", "straja:guard_uniform"),
            Map.entry("resignation-start", "minecraft:barrier"),
            Map.entry("resignation-confirm", "minecraft:barrier"),
            Map.entry("resignation-cancel", "minecraft:arrow"),
            Map.entry("rejoin", "minecraft:arrow"),
            Map.entry("mission-list", "straja:mission_carnet"),
            Map.entry("mission-carnet", "straja:mission_carnet"),
            Map.entry("mission-draft-status", "straja:order_book"),
            Map.entry("mission-draft-sign", "straja:order_book"),
            Map.entry("mission-draft-package", "straja:order_book"),
            Map.entry("mission-draft-write", "straja:carbon_paper"),
            Map.entry("mission-draft-scope", "straja:carbon_paper"),
            Map.entry("mission-template-list", "straja:order_book"),
            Map.entry("mission-budget-adjust", "straja:carbon_paper"),
            Map.entry("cuffs-status", "straja:cuffs"),
            Map.entry("prison-status", "straja:prison_marker"),
            Map.entry("downed-status", "minecraft:clock"),
            Map.entry("custody-remove-head-sack", "straja:head_sack"),
            Map.entry("custody-wake-downed", "minecraft:totem_of_undying"),
            Map.entry("cuffs-item", "straja:cuffs"),
            Map.entry("fine-list", "straja:fine_book"),
            Map.entry("fine-task-list", "straja:fine_notice"),
            Map.entry("fine-draft-status", "straja:fine_book"),
            Map.entry("fine-appeal-list", "straja:fine_book"),
            Map.entry("fine-draft-write", "straja:carbon_paper"),
            Map.entry("fine-warrant", "straja:carbon_paper"),
            Map.entry("delegation-ledger", "straja:order_book"),
            Map.entry("identity-request", "straja:identity_card"),
            Map.entry("identity-list", "straja:identity_card"),
            Map.entry("complaint-list", "straja:archive_folder"),
            Map.entry("complaint-submit", "straja:carbon_paper"),
            Map.entry("room-status", "straja:room_marker"),
            Map.entry("room-release", "straja:room_marker"),
            Map.entry("archive-list", "straja:archive_folder"),
            Map.entry("archive-folder-create", "straja:carbon_paper"),
            Map.entry("report-submit", "straja:carbon_paper"),
            Map.entry("report-status", "minecraft:paper"),
            Map.entry("report-review-list", "straja:archive_folder"),
            Map.entry("petition-request", "straja:carbon_paper"),
            Map.entry("audience-request", "straja:carbon_paper"),
            Map.entry("audience-status", "minecraft:paper"),
            Map.entry("audience-review-list", "straja:archive_folder"),
            Map.entry("admin-personnel", "straja:order_book"),
            Map.entry("admin-roster", "straja:order_book"),
            Map.entry("admin-authorize", "straja:carbon_paper"),
            Map.entry("admin-policies", "straja:order_book"),
            Map.entry("admin-policy-set", "straja:carbon_paper"),
            Map.entry("admin-emergency-status", "straja:alarm_whistle"),
            Map.entry("admin-emergency-alert", "straja:alarm_whistle"),
            Map.entry("admin-emergency-start", "straja:alarm_whistle"),
            Map.entry("admin-emergency-end", "straja:alarm_whistle"),
            Map.entry("tool-cell-confirm", "straja:npc_wand"),
            Map.entry("tool-survey-all", "straja:survey_rod"),
            Map.entry("inspect-documents", "minecraft:spyglass"),
            Map.entry("armory-status", "straja:baton"),
            Map.entry("parole-status", "straja:official_document"),
            Map.entry("parole-file", "straja:carbon_paper"),
            Map.entry("parole-appeal", "straja:carbon_paper"),
            Map.entry("parole-advocate", "straja:identity_card"),
            Map.entry("parole-checkin", "straja:baton"),
            Map.entry("parole-settle", "straja:iou_note"),
            Map.entry("parole-docket", "straja:order_book"),
            // FUN-9/10 detention loop — the jailer desk's own rows.
            Map.entry("job-status", "minecraft:iron_pickaxe"),
            Map.entry("camp-status", "minecraft:campfire"),
            Map.entry("trade-offer", "straja:iou_note"),
            Map.entry("iou-issue", "straja:iou_note"),
            Map.entry("bribe-offer", "minecraft:gold_ingot"),
            Map.entry("debt-status", "straja:fine_book"),
            Map.entry("debt-pay", "minecraft:gold_ingot"),
            Map.entry("bail-pay", "minecraft:gold_ingot"),
            Map.entry("bail-other", "minecraft:gold_ingot"),
            Map.entry("surrender", "minecraft:white_banner"),
            Map.entry("cell-search", "minecraft:spyglass"),
            Map.entry("manhunt-board", "straja:alarm_whistle"),
            Map.entry("transfer-board", "straja:cuffs"),
            Map.entry("bounty-board", "straja:fine_notice"),
            Map.entry("bounty-post", "straja:carbon_paper"),
            Map.entry("inspect-player", "minecraft:spyglass"),
            Map.entry("absence-declare", "straja:carbon_paper"));

    /** Parameterized (op:recordId) prefixes → icon, longest-prefix wins by order. */
    private static final List<Map.Entry<String, String>> ITEM_BY_PREFIX = List.of(
            Map.entry("fine-pay:", "minecraft:gold_ingot"),
            Map.entry("fine-refuse:", "minecraft:barrier"),
            Map.entry("fine-", "straja:fine_book"),
            Map.entry("complaint-confirm:", "minecraft:lime_dye"),
            Map.entry("complaint-", "straja:archive_folder"),
            Map.entry("custody-accept:", "minecraft:lime_dye"),
            Map.entry("custody-refuse:", "minecraft:barrier"),
            Map.entry("custody-release:", "straja:cuff_key"),
            Map.entry("custody-", "straja:cuffs"),
            Map.entry("mission-", "straja:mission_carnet"),
            Map.entry("v2-mission-claim:", "straja:mission_carnet"),
            Map.entry("duty-checkpoint:", "straja:patrol_wand"),
            Map.entry("trades-enroll:", "minecraft:writable_book"),
            Map.entry("join-read:", "straja:archive_folder"),
            Map.entry("join-review:", "straja:seal_stamp"),
            Map.entry("archive-sheet-read:", "straja:archive_document"),
            Map.entry("archive-folder-read:", "straja:archive_folder"),
            Map.entry("archive-folder-issue:", "straja:archive_folder"),
            Map.entry("archive-sheet-new:", "straja:carbon_paper"),
            Map.entry("archive-sheet-edit:", "straja:carbon_paper"),
            Map.entry("archive-recipients:", "straja:official_envelope"),
            Map.entry("archive-sheet-submit:", "straja:seal_stamp"),
            Map.entry("archive-sheet-sign:", "straja:archive_stamp"),
            Map.entry("archive-sheet-copy:", "straja:carbon_paper"),
            Map.entry("archive-sheet-envelope:", "straja:official_envelope"),
            Map.entry("archive-sheet-issue:", "straja:official_document"),
            Map.entry("archive-sheet-revoke:", "minecraft:barrier"),
            Map.entry("archive-", "straja:archive_document"),
            Map.entry("report-review:", "straja:seal_stamp"),
            Map.entry("petition-read:", "straja:archive_folder"),
            Map.entry("petition-review:", "straja:seal_stamp"),
            // FUN-11: parole rows open the hearing page / officer verbs —
            // review is the docket stamp, opens and decisions keep the
            // confirm-page styling their weight deserves.
            Map.entry("parole-review:", "straja:seal_stamp"),
            Map.entry("parole-open:", "straja:seal_stamp"),
            Map.entry("parole-decide-paroled:", "minecraft:lime_dye"),
            Map.entry("parole-decide-denied:", "minecraft:red_dye"),
            Map.entry("parole-decide-conditional:", "straja:iou_note"),
            Map.entry("parole-object:", "straja:alarm_whistle"),
            Map.entry("parole-advocate-answer:", "straja:identity_card"),
            Map.entry("audience-review:", "straja:seal_stamp"),
            Map.entry("incident-", "straja:alarm_whistle"),
            Map.entry("dispatch-", "straja:alarm_whistle"),
            Map.entry("bolo-cancel:", "minecraft:barrier"),
            Map.entry("evidence-return:", "straja:confiscation_receipt"),
            Map.entry("evidence-destroy:", "minecraft:barrier"),
            Map.entry("evidence-", "straja:evidence_bag"),
            Map.entry("admin-", "straja:seal_stamp"),
            Map.entry("tool-npc-remove-confirm:", "minecraft:barrier"),
            Map.entry("tool-npc-remove:", "minecraft:barrier"),
            Map.entry("tool-survey-stamp:", "straja:survey_rod"),
            Map.entry("tool-", "straja:npc_wand"),
            Map.entry("armory-buy:", "minecraft:gold_ingot"),
            Map.entry("armory-reserve:", "straja:iou_note"),
            Map.entry("delegation-", "straja:order_book"),
            Map.entry("manhunt-calloff:", "minecraft:barrier"),
            Map.entry("transfer-join:", "minecraft:arrow"),
            Map.entry("transfer-pickup:", "straja:cuffs"),
            Map.entry("transfer-cancel:", "minecraft:barrier"),
            Map.entry("bounty-cancel:", "minecraft:barrier"),
            Map.entry("army-plan-", "straja:order_book"),
            Map.entry("army-", "straja:baton"));

    /** Ids that open a native form — the click closes the desk, not mutates. */
    private static final Set<String> FORM_ACTIONS = Set.of(
            "quiz-answer", "faction-declare", "incident-report", "bolo-create",
            "evidence-case-view", "arrest-handoff", "reputation-view",
            "reputation-correction", "mission-draft-write", "mission-draft-scope",
            "mission-budget-adjust", "fine-draft-write", "fine-warrant",
            "complaint-submit", "archive-folder-create", "report-submit",
            "petition-request", "audience-request", "admin-authorize",
            "admin-policy-set", "admin-emergency-alert", "admin-emergency-start",
            "parole-file", "parole-appeal", "parole-advocate",
            "trade-offer", "iou-issue", "bail-other", "bounty-post",
            "inspect-player", "absence-declare");

    /** Parameterized ops that open a native form (never confirm-gated). */
    private static final Set<String> FORM_PREFIXES = Set.of(
            "mission-invite:", "mission-report:", "mission-fail:", "trades-enroll:",
            "join-review:", "complaint-report:", "complaint-review:",
            "complaint-withdraw:", "fine-appeal:", "fine-appeal-review:",
            "archive-folder-issue:", "archive-sheet-new:", "archive-sheet-edit:",
            "archive-recipients:", "archive-sheet-sign:", "archive-sheet-copy:",
            "archive-sheet-envelope:", "archive-sheet-issue:", "report-review:",
            "petition-review:", "audience-review:", "incident-resolve:",
            "evidence-transfer:", "evidence-destroy:", "tool-npc-rename:",
            "tool-npc-skin:");

    /**
     * Ids that open a live desk page — the menu stays open and swaps pages,
     * so the lore must not promise a chat dump.
     */
    private static final Set<String> PAGE_ACTIONS = Set.of(
            "v2-professional-work", "trades-list", "dispatch-board",
            "army-status", "army-history",
            "parole-status", "parole-docket",
            "manhunt-board", "transfer-board", "bounty-board");

    /** Ids whose result is a chat dump (status, lists, ledger text). */
    private static final Set<String> CHAT_ACTIONS = Set.of(
            "rules", "guard-status", "v2-personnel-status", "v2-promotion-status",
            "v2-document-status", "v2-equipment-status", "v2-campaign-status",
            "trades-promote", "recruit",
            "training-progress", "training-promote", "incident-list",
            "duty-roster", "bolo-list", "reputation-self",
            "arrest-record", "arrest-record-admin", "evidence-list",
            "cuffs-status", "prison-status", "downed-status", "fine-list",
            "identity-list", "fine-task-list", "fine-draft-status",
            "fine-appeal-list", "delegation-ledger", "complaint-list",
            "room-status", "archive-list", "report-status", "report-review-list",
            "audience-status", "audience-review-list", "admin-personnel",
            "admin-roster", "admin-policies", "admin-emergency-status",
            "armory-status", "mission-list", "mission-draft-status",
            "mission-template-list", "inspect-documents",
            "job-status", "camp-status", "debt-status");

    /** Parameterized ops whose result is a chat dump. */
    private static final Set<String> CHAT_PREFIXES = Set.of(
            "admin-dossier:", "petition-read:", "join-read:",
            "archive-folder-read:", "archive-sheet-read:",
            "tool-npc-record:");

    /** Ids that hand the player a physical item. */
    private static final Set<String> GIVE_ACTIONS = Set.of(
            "identity-request", "mission-carnet", "training-manual", "cuffs-item",
            "duty-kit", "duty-food", "duty-coins", "duty-salary");
    private static final Set<String> GIVE_PREFIXES = Set.of(
            "armory-buy:", "armory-reserve:", "mission-template-issue:");

    /** What an immediate action does, by id or, with a trailing separator, by prefix. */
    private static final Map<String, String> EFFECTS = Map.ofEntries(
            Map.entry("application-submit", Tr.n("Ask to join the Straja.")),
            Map.entry("duty-start", Tr.n("Start your shift, paid by the hour.")),
            Map.entry("duty-stop", Tr.n("End your shift; your wages stay on record.")),
            Map.entry("duty-checkpoint:", Tr.n("Also registers by itself when you are there.")),
            Map.entry("duty-salary", Tr.n("Collect the wages you have earned.")),
            Map.entry("duty-food", Tr.n("Get a portion of food.")),
            Map.entry("duty-kit", Tr.n("Get the equipment of your rank.")),
            Map.entry("work-start", Tr.n("Start a paid shift for your trade.")),
            Map.entry("identity-request", Tr.n("Get your identity card.")),
            Map.entry("mission-carnet", Tr.n("Get a book for writing orders.")),
            Map.entry("training-manual", Tr.n("Get the guard's manual.")),
            Map.entry("cuffs-item", Tr.n("Get a pair of handcuffs.")),
            Map.entry("rejoin", Tr.n("Come back to the Straja after resigning.")),
            Map.entry("resignation-start", Tr.n("Say that you are leaving the Straja.")),
            Map.entry("resignation-cancel", Tr.n("Stay in the Straja.")),
            Map.entry("resignation-confirm", Tr.n("Leave the Straja for good.")),
            Map.entry("army-enlist", Tr.n("Join the military unit.")),
            Map.entry("army-signup:", Tr.n("Sign up for this operation.")),
            Map.entry("army-report:", Tr.n("Confirm that you are at the muster.")),
            Map.entry("army-plan-", Tr.n("Announce the operation to the whole unit.")),
            Map.entry("mission-accept:", Tr.n("Take the mission.")),
            Map.entry("mission-join:", Tr.n("Join the others on the mission.")),
            Map.entry("mission-decline:", Tr.n("Turn the mission down.")),
            Map.entry("mission-complete:", Tr.n("Report the mission as done.")),
            Map.entry("mission-reward:", Tr.n("Collect the mission reward.")),
            Map.entry("mission-draft-sign", Tr.n("Sign the order you wrote.")),
            Map.entry("mission-draft-package", Tr.n("Seal the order so you can hand it over.")),
            Map.entry("bribe-decline", Tr.n("Refuse the bribe; it is reported.")),
            Map.entry("trade-decline", Tr.n("Nothing changes hands.")),
            Map.entry("cell-search", Tr.n("Look for hidden items in the cell.")),
            Map.entry("custody-remove-head-sack", Tr.n("The person can see again.")),
            Map.entry("custody-wake-downed", Tr.n("You come to again.")),
            Map.entry("parole-checkin", Tr.n("Confirm that you keep to your parole.")),
            Map.entry("admin-emergency-end", Tr.n("Shifts go back to normal.")),
            Map.entry("incident-accept:", Tr.n("Take the incident.")),
            Map.entry("dispatch-accept:", Tr.n("Take the call.")));

    private static String effect(String actionId) {
        String exact = EFFECTS.get(actionId);
        if (exact != null) return Tr.t(exact);
        for (var entry : EFFECTS.entrySet()) {
            String key = entry.getKey();
            if ((key.endsWith(":") || key.endsWith("-")) && actionId.startsWith(key)) return Tr.t(entry.getValue());
        }
        return null;
    }

    /** Immediate money-spending or record-destroying mutations gated by a YES/NO page. */
    private static final Set<String> CONFIRM_ACTIONS = Set.of(
            "room-release", "army-leave", "parole-settle",
            "bribe-offer", "debt-pay", "bail-pay", "surrender",
            "bribe-accept", "trade-accept");
    private static final Set<String> CONFIRM_PREFIXES = Set.of(
            "fine-pay:", "fine-refuse:", "complaint-confirm:",
            "custody-accept:", "custody-refuse:", "custody-release:",
            "armory-buy:", "armory-reserve:",
            "admin-promote:", "admin-demote:", "admin-suspend:",
            "admin-fire:", "admin-reinstate:", "fine-task-arrest:",
            "bolo-cancel:", "evidence-return:", "evidence-deposit:",
            "archive-sheet-submit:", "archive-sheet-revoke:",
            "tool-npc-remove-confirm:",
            "parole-open:", "parole-decide-paroled:", "parole-decide-denied:",
            "parole-decide-conditional:",
            "manhunt-calloff:", "transfer-cancel:", "bounty-cancel:");

    /** The icon stack for one surface action; label passes through as the name. */
    public static DeskIcon icon(String label, String actionId) {
        return new DeskIcon(itemFor(actionId), label, lore(actionId));
    }

    /** Registry item id for an action id — paper for anything unmapped. */
    public static String itemFor(String actionId) {
        if (actionId == null || actionId.isBlank()) return DeskIcon.FALLBACK_ITEM;
        String exact = ITEM_BY_ID.get(actionId);
        if (exact != null) return exact;
        for (var entry : ITEM_BY_PREFIX) {
            if (actionId.startsWith(entry.getKey())) return entry.getValue();
        }
        if (actionId.startsWith("faq:")) return "minecraft:writable_book";
        if (actionId.startsWith("main:") || actionId.startsWith("more:")) {
            return "minecraft:arrow";
        }
        return DeskIcon.FALLBACK_ITEM;
    }

    /** 1–3 lines telling the player what the click does next. */
    public static List<String> lore(String actionId) {
        if (actionId == null || actionId.isBlank()) {
            return List.of(Tr.t("Runs immediately."));
        }
        if (needsConfirm(actionId)) {
            var lines = new java.util.ArrayList<String>();
            lines.add(Tr.t("Asks for confirmation."));
            lines.addAll(consequence(actionId));
            return List.copyOf(lines);
        }
        if (actionId.startsWith("faq:")) return faqLore(actionId);
        if (isPage(actionId)) return List.of(Tr.t("Opens the page."));
        if (isForm(actionId)) return List.of(Tr.t("Opens the form."));
        String effect = effect(actionId);
        if (effect != null) return List.of(effect);
        if (isGive(actionId)) return List.of(Tr.t("You receive the item."), Tr.t("Runs immediately."));
        if (isChat(actionId)) return List.of(Tr.t("Shows the result in chat."));
        return List.of(Tr.t("Runs immediately."));
    }

    /**
     * What the confirm page's DA button actually executes. Most gated actions
     * run themselves; two-step actions (a confirm token on the chat/provider
     * paths) name the execution id here so DA never lands on the ask again.
     */
    public static String confirmExecId(String actionId) {
        return "army-leave".equals(actionId) ? "army-leave-confirm" : actionId;
    }

    /** True when the action is an immediate mutation that needs a YES/NO page. */
    public static boolean needsConfirm(String actionId) {
        if (actionId == null) return false;
        if (CONFIRM_ACTIONS.contains(actionId)) return true;
        for (String prefix : CONFIRM_PREFIXES) {
            if (actionId.startsWith(prefix)) return true;
        }
        return false;
    }

    /** Consequence lines shown on the confirm page's subject item. */
    public static List<String> consequence(String actionId) {
        if (actionId == null) return List.of(Tr.t("The action runs immediately."));
        if (actionId.startsWith("fine-pay:")) {
            return List.of(Tr.t("The fine is paid immediately"), Tr.t("from your coins."));
        }
        if (actionId.startsWith("fine-refuse:")) {
            return List.of(Tr.t("The refusal is recorded and"), Tr.t("starts disciplinary action."));
        }
        if (actionId.startsWith("complaint-confirm:")) {
            return List.of(Tr.t("The complaint is closed"), Tr.t("as resolved."));
        }
        if ("room-release".equals(actionId)) {
            return List.of(Tr.t("The room is freed immediately;"), Tr.t("the request cannot be undone."));
        }
        if ("army-leave".equals(actionId)) {
            return List.of(Tr.t("You leave the military unit;"), Tr.t("your operation sign-ups are canceled."));
        }
        if ("parole-settle".equals(actionId)) {
            return List.of(Tr.t("Bail is taken immediately"), Tr.t("from your work credit."));
        }
        if (actionId.startsWith("parole-open:")) {
            return List.of(Tr.t("The hearing begins; the prisoner"), Tr.t("must be present."));
        }
        if (actionId.startsWith("parole-decide-paroled:")) {
            return List.of(Tr.t("The prisoner is released immediately"), Tr.t("under supervision terms."));
        }
        if (actionId.startsWith("parole-decide-denied:")) {
            return List.of(Tr.t("The request is rejected;"), Tr.t("you may refile after a waiting period."));
        }
        if (actionId.startsWith("parole-decide-conditional:")) {
            return List.of(Tr.t("Release waits for bail"), Tr.t("to be paid within its window."));
        }
        if (actionId.startsWith("custody-accept:")) {
            return List.of(Tr.t("You accept the request; you will be"), Tr.t("cuffed immediately."));
        }
        if (actionId.startsWith("custody-refuse:")) {
            return List.of(Tr.t("You refuse the request; for a surrender,"), Tr.t("refusing knocks you down."));
        }
        if (actionId.startsWith("custody-release:")) {
            return List.of(Tr.t("The person is freed immediately"), Tr.t("from custody."));
        }
        if ("bribe-offer".equals(actionId)) {
            return List.of(Tr.t("The bribe offer reaches the guard;"),
                    Tr.t("a refusal reports you."));
        }
        if ("bribe-accept".equals(actionId)) {
            return List.of(Tr.t("You take the bribe; the cell door opens;"),
                    Tr.t("the act is written in the log."));
        }
        if ("debt-pay".equals(actionId)) {
            return List.of(Tr.t("Payment is taken from your coins now"),
                    Tr.t("and covers your debts in order."));
        }
        if ("bail-pay".equals(actionId)) {
            return List.of(Tr.t("Bail is paid now;"),
                    Tr.t("covering a capture debt sets you free."));
        }
        if ("surrender".equals(actionId)) {
            return List.of(Tr.t("You surrender: the next arrest"),
                    Tr.t("succeeds without knocking you down."));
        }
        if ("trade-accept".equals(actionId)) {
            return List.of(Tr.t("Payment leaves your work credit"),
                    Tr.t("and the items reach you immediately."));
        }
        if (actionId.startsWith("manhunt-calloff:")) {
            return List.of(Tr.t("The manhunt stops for"), Tr.t("every remaining fugitive."));
        }
        if (actionId.startsWith("transfer-cancel:")) {
            return List.of(Tr.t("The transfer is canceled; the prisoner"), Tr.t("returns to custody."));
        }
        if (actionId.startsWith("bounty-cancel:")) {
            return List.of(Tr.t("The bounty and its linked BOLO"), Tr.t("are withdrawn immediately."));
        }
        if (actionId.startsWith("armory-buy:")) {
            return List.of(Tr.t("You buy the equipment; the coins"), Tr.t("are taken from your inventory now."));
        }
        if (actionId.startsWith("armory-reserve:")) {
            return List.of(Tr.t("You reserve the equipment; the"), Tr.t("requisition points are taken now."));
        }
        if (actionId.startsWith("admin-")) {
            return List.of(Tr.t("The change applies immediately"), Tr.t("and is written in the audit log."));
        }
        if (actionId.startsWith("fine-task-arrest:")) {
            return List.of(Tr.t("Starts the arrest procedure"), Tr.t("for this task."));
        }
        if (actionId.startsWith("bolo-cancel:")) {
            return List.of(Tr.t("The BOLO is withdrawn immediately."));
        }
        if (actionId.startsWith("evidence-return:")) {
            return List.of(Tr.t("The piece is returned immediately"), Tr.t("to its owner."));
        }
        if (actionId.startsWith("evidence-deposit:")) {
            return List.of(Tr.t("The evidence enters the Archive store"), Tr.t("and leaves your custody."));
        }
        if (actionId.startsWith("archive-sheet-submit:")) {
            return List.of(Tr.t("The sheet goes out for signing and"), Tr.t("can no longer be edited."));
        }
        if (actionId.startsWith("archive-sheet-revoke:")) {
            return List.of(Tr.t("The signed document is revoked;"), Tr.t("it can no longer be used."));
        }
        if (actionId.startsWith("tool-npc-remove-confirm:")) {
            return List.of(Tr.t("The NPC is removed or its link"), Tr.t("is detached: this cannot be undone."));
        }
        return List.of(Tr.t("The action runs immediately"), Tr.t("and cannot be undone."));
    }

    /** Header item: the role icon (GuiTheme fallback chain) + wrapped guidance. */
    public static DeskIcon header(String roleId, String title, String guidance) {
        String itemId = GuiTheme.roleIconItemId("straja:" + (roleId == null ? "" : roleId));
        if (itemId == null) itemId = DeskIcon.FALLBACK_ITEM;
        var lore = new java.util.ArrayList<>(DeskLayout.wrapLore(guidance, DeskLayout.LORE_WRAP));
        if (lore.isEmpty()) lore.add(Tr.t("Choose an action."));
        return new DeskIcon(itemId, title, lore);
    }

    private static boolean isPage(String actionId) {
        // The live-page ops: plain ids plus the two parameterized viewers —
        // digest rows and the trades enrolment tiles share the mechanic.
        return PAGE_ACTIONS.contains(actionId) || actionId.startsWith("parole-review:");
    }

    private static boolean isForm(String actionId) {
        if (FORM_ACTIONS.contains(actionId)) return true;
        for (String prefix : FORM_PREFIXES) {
            if (actionId.startsWith(prefix)) return true;
        }
        return false;
    }

    private static boolean isChat(String actionId) {
        if (CHAT_ACTIONS.contains(actionId)) return true;
        for (String prefix : CHAT_PREFIXES) {
            if (actionId.startsWith(prefix)) return true;
        }
        return false;
    }

    private static boolean isGive(String actionId) {
        if (GIVE_ACTIONS.contains(actionId)) return true;
        for (String prefix : GIVE_PREFIXES) {
            if (actionId.startsWith(prefix)) return true;
        }
        return false;
    }

    private static List<String> faqLore(String actionId) {
        var target = NpcFaqSurface.parseTarget(actionId.substring("faq:".length()));
        if (target.isEmpty()) return List.of(Tr.t("Frequently asked questions."));
        return switch (target.get().kind()) {
            case "menu" -> List.of(Tr.t("Opens the topic."));
            case "answer" -> List.of(Tr.t("Shows the answer."));
            default -> List.of(Tr.t("Frequently asked questions."));
        };
    }
}
