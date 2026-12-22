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
            Map.entry("application-submit", Tr.n("Ceri să intri în Strajă.")),
            Map.entry("duty-start", Tr.n("Pornești tura; ești plătit pe oră.")),
            Map.entry("duty-stop", Tr.n("Închei tura; salariul rămâne în sold.")),
            Map.entry("duty-checkpoint:", Tr.n("Se înregistrează și singur, la fața locului.")),
            Map.entry("duty-salary", Tr.n("Primești salariul strâns.")),
            Map.entry("duty-food", Tr.n("Primești o porție de mâncare.")),
            Map.entry("duty-kit", Tr.n("Primești echipamentul rangului tău.")),
            Map.entry("work-start", Tr.n("Pornești tura de meseriaș, plătită pe oră.")),
            Map.entry("identity-request", Tr.n("Primești buletinul tău.")),
            Map.entry("mission-carnet", Tr.n("Primești un carnet pentru ordine.")),
            Map.entry("training-manual", Tr.n("Primești manualul străjerului.")),
            Map.entry("cuffs-item", Tr.n("Primești o pereche de cătușe.")),
            Map.entry("rejoin", Tr.n("Revii în Strajă după demisie.")),
            Map.entry("resignation-start", Tr.n("Anunți că pleci din Strajă.")),
            Map.entry("resignation-cancel", Tr.n("Rămâi în Strajă.")),
            Map.entry("resignation-confirm", Tr.n("Pleci definitiv din Strajă.")),
            Map.entry("army-enlist", Tr.n("Intri în unitatea militară.")),
            Map.entry("army-signup:", Tr.n("Te înscrii la această operație.")),
            Map.entry("army-report:", Tr.n("Confirmi că ai ajuns la adunare.")),
            Map.entry("army-plan-", Tr.n("Anunți operația întregii unități.")),
            Map.entry("mission-accept:", Tr.n("Primești misiunea.")),
            Map.entry("mission-join:", Tr.n("Te alături celor din misiune.")),
            Map.entry("mission-decline:", Tr.n("Refuzi misiunea.")),
            Map.entry("mission-complete:", Tr.n("Raportezi că misiunea e gata.")),
            Map.entry("mission-reward:", Tr.n("Primești recompensa misiunii.")),
            Map.entry("mission-draft-sign", Tr.n("Semnezi ordinul scris de tine.")),
            Map.entry("mission-draft-package", Tr.n("Sigilezi ordinul ca să-l poți preda.")),
            Map.entry("bribe-decline", Tr.n("Refuzi mita; se raportează.")),
            Map.entry("trade-decline", Tr.n("Nu se schimbă nimic.")),
            Map.entry("cell-search", Tr.n("Cauți obiecte ascunse în celulă.")),
            Map.entry("custody-remove-head-sack", Tr.n("Persoana vede din nou.")),
            Map.entry("custody-wake-downed", Tr.n("Îți revii din leșin.")),
            Map.entry("parole-checkin", Tr.n("Confirmi că respecți eliberarea.")),
            Map.entry("admin-emergency-end", Tr.n("Turele revin la normal.")),
            Map.entry("incident-accept:", Tr.n("Preiei incidentul.")),
            Map.entry("dispatch-accept:", Tr.n("Preiei apelul.")));

    private static String effect(String actionId) {
        String exact = EFFECTS.get(actionId);
        if (exact != null) return Tr.t(exact);
        for (var entry : EFFECTS.entrySet()) {
            String key = entry.getKey();
            if ((key.endsWith(":") || key.endsWith("-")) && actionId.startsWith(key)) return Tr.t(entry.getValue());
        }
        return null;
    }

    /** Immediate money-spending or record-destroying mutations gated by a DA/NU page. */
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

    /** 1–3 Romanian lines telling the player what the click does next. */
    public static List<String> lore(String actionId) {
        if (actionId == null || actionId.isBlank()) {
            return List.of(Tr.t("Se execută imediat."));
        }
        if (needsConfirm(actionId)) {
            var lines = new java.util.ArrayList<String>();
            lines.add(Tr.t("Cere confirmare."));
            lines.addAll(consequence(actionId));
            return List.copyOf(lines);
        }
        if (actionId.startsWith("faq:")) return faqLore(actionId);
        if (isPage(actionId)) return List.of(Tr.t("Deschide pagina."));
        if (isForm(actionId)) return List.of(Tr.t("Deschide formularul."));
        String effect = effect(actionId);
        if (effect != null) return List.of(effect);
        if (isGive(actionId)) return List.of(Tr.t("Primești obiectul."), Tr.t("Se execută imediat."));
        if (isChat(actionId)) return List.of(Tr.t("Afișează rezultatul în chat."));
        return List.of(Tr.t("Se execută imediat."));
    }

    /**
     * What the confirm page's DA button actually executes. Most gated actions
     * run themselves; two-step actions (a confirm token on the chat/provider
     * paths) name the execution id here so DA never lands on the ask again.
     */
    public static String confirmExecId(String actionId) {
        return "army-leave".equals(actionId) ? "army-leave-confirm" : actionId;
    }

    /** True when the action is an immediate mutation that needs a DA/NU page. */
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
        if (actionId == null) return List.of(Tr.t("Acțiunea se execută imediat."));
        if (actionId.startsWith("fine-pay:")) {
            return List.of(Tr.t("Amenda este achitată imediat"), Tr.t("din monedele tale."));
        }
        if (actionId.startsWith("fine-refuse:")) {
            return List.of(Tr.t("Refuzul este înregistrat și"), Tr.t("pornește procedura disciplinară."));
        }
        if (actionId.startsWith("complaint-confirm:")) {
            return List.of(Tr.t("Plângerea se închide"), Tr.t("ca soluționată."));
        }
        if ("room-release".equals(actionId)) {
            return List.of(Tr.t("Camera se eliberează imediat;"), Tr.t("cererea nu poate fi anulată."));
        }
        if ("army-leave".equals(actionId)) {
            return List.of(Tr.t("Părăsești unitatea militară;"), Tr.t("înscrierile la operații se anulează."));
        }
        if ("parole-settle".equals(actionId)) {
            return List.of(Tr.t("Cauțiunea se ia imediat"), Tr.t("din creditul de muncă."));
        }
        if (actionId.startsWith("parole-open:")) {
            return List.of(Tr.t("Ședința începe; deținutul"), Tr.t("trebuie să fie prezent."));
        }
        if (actionId.startsWith("parole-decide-paroled:")) {
            return List.of(Tr.t("Deținutul este eliberat imediat"), Tr.t("sub condiții de supraveghere."));
        }
        if (actionId.startsWith("parole-decide-denied:")) {
            return List.of(Tr.t("Cererea este respinsă;"), Tr.t("redepunerea pornește după răgaz."));
        }
        if (actionId.startsWith("parole-decide-conditional:")) {
            return List.of(Tr.t("Eliberarea așteaptă plata"), Tr.t("cauțiunii în fereastra ei."));
        }
        if (actionId.startsWith("custody-accept:")) {
            return List.of(Tr.t("Accepți cererea — vei fi"), Tr.t("încătușat imediat."));
        }
        if (actionId.startsWith("custody-refuse:")) {
            return List.of(Tr.t("Refuzi cererea; la o predare"), Tr.t("refuzul te doboară."));
        }
        if (actionId.startsWith("custody-release:")) {
            return List.of(Tr.t("Persoana este eliberată imediat"), Tr.t("din custodie."));
        }
        if ("bribe-offer".equals(actionId)) {
            return List.of(Tr.t("Oferta de mită ajunge la străjer;"),
                    Tr.t("un refuz te raportează."));
        }
        if ("bribe-accept".equals(actionId)) {
            return List.of(Tr.t("Iei mita — ușa celulei se deschide;"),
                    Tr.t("actul se scrie în jurnal."));
        }
        if ("debt-pay".equals(actionId)) {
            return List.of(Tr.t("Plata se ia imediat din monedele tale"),
                    Tr.t("și acoperă datoriile în ordine."));
        }
        if ("bail-pay".equals(actionId)) {
            return List.of(Tr.t("Cauțiunea se plătește acum;"),
                    Tr.t("o datorie de captură acoperită eliberează."));
        }
        if ("surrender".equals(actionId)) {
            return List.of(Tr.t("Te predai — următoarea reținere"),
                    Tr.t("reusșește fără doborâre."));
        }
        if ("trade-accept".equals(actionId)) {
            return List.of(Tr.t("Plata pleacă din creditul tău de muncă"),
                    Tr.t("și obiectele îți ajung imediat."));
        }
        if (actionId.startsWith("manhunt-calloff:")) {
            return List.of(Tr.t("Vânătoarea se oprește pentru"), Tr.t("toți fugitivii rămași."));
        }
        if (actionId.startsWith("transfer-cancel:")) {
            return List.of(Tr.t("Cursa se anulează; deținutul"), Tr.t("revine în custodie."));
        }
        if (actionId.startsWith("bounty-cancel:")) {
            return List.of(Tr.t("Recompensa și BOLO-ul legat"), Tr.t("se retrag imediat."));
        }
        if (actionId.startsWith("armory-buy:")) {
            return List.of(Tr.t("Cumperi echipamentul; monedele"), Tr.t("se iau imediat din inventar."));
        }
        if (actionId.startsWith("armory-reserve:")) {
            return List.of(Tr.t("Rezervi echipamentul; punctele"), Tr.t("de rechiziție se iau imediat."));
        }
        if (actionId.startsWith("admin-")) {
            return List.of(Tr.t("Schimbarea se aplică imediat"), Tr.t("și se scrie în jurnalul de audit."));
        }
        if (actionId.startsWith("fine-task-arrest:")) {
            return List.of(Tr.t("Pornește procedura de arestare"), Tr.t("pentru această sarcină."));
        }
        if (actionId.startsWith("bolo-cancel:")) {
            return List.of(Tr.t("BOLO-ul se retrage imediat."));
        }
        if (actionId.startsWith("evidence-return:")) {
            return List.of(Tr.t("Piesa se înapoiază imediat"), Tr.t("proprietarului."));
        }
        if (actionId.startsWith("evidence-deposit:")) {
            return List.of(Tr.t("Proba intră în depozitul Arhivei"), Tr.t("și iese din custodia ta."));
        }
        if (actionId.startsWith("archive-sheet-submit:")) {
            return List.of(Tr.t("Foaia pleacă la semnat și"), Tr.t("nu se mai poate edita."));
        }
        if (actionId.startsWith("archive-sheet-revoke:")) {
            return List.of(Tr.t("Actul semnat este revocat;"), Tr.t("nu mai poate fi folosit."));
        }
        if (actionId.startsWith("tool-npc-remove-confirm:")) {
            return List.of(Tr.t("NPC-ul este eliminat sau legătura"), Tr.t("detașată — nu se poate anula."));
        }
        return List.of(Tr.t("Acțiunea se execută imediat"), Tr.t("și nu se poate anula."));
    }

    /** Header item: the role icon (GuiTheme fallback chain) + wrapped guidance. */
    public static DeskIcon header(String roleId, String title, String guidance) {
        String itemId = GuiTheme.roleIconItemId("straja:" + (roleId == null ? "" : roleId));
        if (itemId == null) itemId = DeskIcon.FALLBACK_ITEM;
        var lore = new java.util.ArrayList<>(DeskLayout.wrapLore(guidance, DeskLayout.LORE_WRAP));
        if (lore.isEmpty()) lore.add(Tr.t("Alege o acțiune."));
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
        if (target.isEmpty()) return List.of(Tr.t("Întrebări frecvente."));
        return switch (target.get().kind()) {
            case "menu" -> List.of(Tr.t("Deschide tema."));
            case "answer" -> List.of(Tr.t("Afișează răspunsul."));
            default -> List.of(Tr.t("Întrebări frecvente."));
        };
    }
}
