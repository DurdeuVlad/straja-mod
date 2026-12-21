package com.dwurdy.straja.adapter.in.menu;

import com.dwurdy.straja.application.port.in.ParoleUseCase;
import com.dwurdy.straja.domain.model.ArmyOperation;
import com.dwurdy.straja.domain.model.ArmyUnit;
import com.dwurdy.straja.domain.model.BountyRecord;
import com.dwurdy.straja.domain.model.DispatchCall;
import com.dwurdy.straja.domain.model.HearingRecord;
import com.dwurdy.straja.domain.model.ManhuntRecord;
import com.dwurdy.straja.domain.model.Tr;
import com.dwurdy.straja.domain.model.TransferRecord;
import java.util.ArrayList;
import java.util.List;

/**
 * Live-data desk pages: content recomputed from service snapshots on every
 * render — the parole docket and hearing detail, the dispatch board, trades
 * enrolment, the army views. Pure builders over domain records; the session
 * fetches the snapshots so nothing here imports Minecraft.
 */
public final class DeskDynamicPages {
    public static final String PAROLE_STATUS = "parole-status";
    public static final String PAROLE_DOCKET = "parole-docket";
    public static final String PAROLE_HEARING = "parole-hearing";
    public static final String ARMY_STATUS = "army-status";
    public static final String ARMY_HISTORY = "army-history";
    public static final String TRADES = "trades";
    public static final String DISPATCH = "dispatch";
    public static final String V2_OFFER = "v2-offer";
    public static final String MANHUNT = "manhunt";
    public static final String TRANSFER = "transfer";
    public static final String BOUNTY = "bounty";

    private DeskDynamicPages() {}

    /**
     * Maps an action id to the dynamic page it opens inside the desk, or null
     * when the action keeps its normal dispatch (mutations, forms, gives).
     */
    static DeskPageSource.DynamicPage sourceFor(String actionId) {
        if (actionId == null) return null;
        if (actionId.startsWith("parole-review:")) {
            return new DeskPageSource.DynamicPage(
                    PAROLE_HEARING, actionId.substring("parole-review:".length()), 0);
        }
        return switch (actionId) {
            case "parole-status" -> new DeskPageSource.DynamicPage(PAROLE_STATUS, "", 0);
            case "parole-docket" -> new DeskPageSource.DynamicPage(PAROLE_DOCKET, "", 0);
            case "army-status" -> new DeskPageSource.DynamicPage(ARMY_STATUS, "", 0);
            case "army-history" -> new DeskPageSource.DynamicPage(ARMY_HISTORY, "", 0);
            case "trades-list" -> new DeskPageSource.DynamicPage(TRADES, "", 0);
            case "dispatch-board" -> new DeskPageSource.DynamicPage(DISPATCH, "", 0);
            case "manhunt-board" -> new DeskPageSource.DynamicPage(MANHUNT, "", 0);
            case "transfer-board" -> new DeskPageSource.DynamicPage(TRANSFER, "", 0);
            case "bounty-board" -> new DeskPageSource.DynamicPage(BOUNTY, "", 0);
            default -> null;
        };
    }

    // ---------- parole ----------

    /**
     * The prisoner's own view: the ledger checks as one tile each, plus the
     * rows the jailer desk would show underneath (file, advocate, settle,
     * check-in) so the status page is actionable in place.
     */
    static DeskPage paroleStatus(List<ParoleUseCase.Check> checks,
                                 ParoleUseCase.ParoleSurface surface) {
        var items = new ArrayList<DeskButton>();
        if (checks != null) {
            for (ParoleUseCase.Check check : checks) {
                if (check == null) continue;
                var lore = new ArrayList<String>();
                if (check.detail() != null && !check.detail().isBlank()) {
                    lore.add(check.detail());
                }
                lore.add(check.ok() ? Tr.t("Îndeplinit.") : Tr.t("Neîndeplinit încă."));
                items.add(button(new DeskIcon(
                        check.ok() ? "minecraft:lime_dye" : "minecraft:red_dye",
                        checkLabel(check.key()) + (check.ok() ? " ✓" : " ✗"),
                        List.copyOf(lore)), null));
            }
        }
        if (surface != null) {
            if (surface.prisoner() && surface.eligible()
                    && surface.pendingId().isEmpty() && surface.conditionalId().isEmpty()) {
                items.add(button(DeskActionStyle.icon(
                        Tr.t("Cere eliberarea condiționată"), "parole-file"), "parole-file"));
                items.add(button(DeskActionStyle.icon(
                        Tr.t("Contează sentința"), "parole-appeal"), "parole-appeal"));
            }
            if (!surface.pendingId().isEmpty()) {
                items.add(button(new DeskIcon("straja:seal_stamp",
                        Tr.t("Dosar %s — %s", surface.pendingId(), surface.pendingKind()),
                        List.of(Tr.t("Depus, în așteptarea ședinței."))), null));
            }
            if (!surface.pendingId().isEmpty()
                    && !"AGREED".equals(surface.advocateStatus())) {
                items.add(button(DeskActionStyle.icon(
                        Tr.t("Desemnează un avocat"), "parole-advocate"), "parole-advocate"));
            }
            if (!surface.conditionalId().isEmpty()) {
                items.add(button(DeskActionStyle.icon(
                        Tr.t("Plătește cauțiunea (%s credite)", surface.bailAmount()),
                        "parole-settle"), "parole-settle"));
            }
            if (surface.parolee()) {
                items.add(button(DeskActionStyle.icon(
                        Tr.t("Raportează-te (check-in)"), "parole-checkin"), "parole-checkin"));
            }
        }
        return DeskLayout.grid(Tr.t("Eliberare condiționată — statut"),
                new DeskIcon("straja:official_document", Tr.t("Statutul tău"),
                        List.of(Tr.t("Condițiile contabilității pentru eliberare."))),
                items, 0, true);
    }

    /** The officer's ordered docket — one tile per pending case. */
    static DeskPage paroleDocket(List<HearingRecord> docket, int page) {
        var items = new ArrayList<DeskButton>();
        if (docket != null) {
            for (HearingRecord h : docket) {
                if (h == null) continue;
                var lore = new ArrayList<String>();
                lore.add(h.kind + " · " + h.status);
                if (h.reason != null && !h.reason.isBlank()) {
                    lore.addAll(DeskLayout.wrapLore(Tr.t("Motiv: %s", h.reason), DeskLayout.LORE_WRAP));
                }
                if (h.objections > 0) lore.add(Tr.t("Obiecții: %s", h.objections));
                items.add(button(new DeskIcon("straja:seal_stamp",
                        h.id + " · " + bounded(h.prisonerName, 24),
                        List.copyOf(lore)), "parole-review:" + h.id));
            }
        }
        if (items.isEmpty()) {
            items.add(button(new DeskIcon("minecraft:paper",
                    Tr.t("Niciun dosar în așteptare"),
                    List.of(Tr.t("Dozarul e gol — liniște pe front."))), null));
        }
        return DeskLayout.grid(Tr.t("Dosare de eliberare"),
                new DeskIcon("straja:order_book", Tr.t("Dozarul zilei"),
                        List.of(Tr.t("Dosarele așteaptă ședința."), Tr.t("Deschide un dosar pentru detalii."))),
                items, page, true);
    }

    /**
     * One hearing: the case facts as info tiles and the officer's verbs as
     * action rows. Decision rows stay visible while the objection window is
     * open — the service names the wait if clicked early.
     */
    static DeskPage paroleHearing(HearingRecord h, long nowMs) {
        var items = new ArrayList<DeskButton>();
        if (h == null) {
            return DeskLayout.info(Tr.t("Dosar dispărut"),
                    new DeskIcon("minecraft:barrier", Tr.t("Dosar închis"),
                            List.of(Tr.t("Dosarul nu mai există"), Tr.t("sau a fost deja decis."))),
                    true);
        }
        items.add(button(new DeskIcon("straja:seal_stamp",
                h.id + " · " + h.kind + " · " + h.status,
                List.of(Tr.t("Deținut: %s", bounded(h.prisonerName, 30)))), null));
        if (h.reason != null && !h.reason.isBlank()) {
            items.add(button(new DeskIcon("minecraft:paper", Tr.t("Motiv"),
                    DeskLayout.wrapLore(h.reason, DeskLayout.LORE_WRAP)), null));
        }
        if ("HEARING".equals(h.status)) {
            long left = Math.max(0, (h.objectionUntil - nowMs) / 60_000L);
            items.add(button(new DeskIcon("minecraft:clock",
                    Tr.t("Fereastră obiecții: %s min", left),
                    List.of(Tr.t("Obiecții primite: %s", h.objections),
                            left > 0 ? Tr.t("Decizia se deblochează la capătul ferestrei.")
                                    : Tr.t("Fereastra s-a închis — decizia e liberă."))), null));
        }
        if (h.advocateName != null && !h.advocateName.isBlank()) {
            items.add(button(new DeskIcon("straja:identity_card",
                    Tr.t("Avocat: %s", bounded(h.advocateName, 24)),
                    List.of(Tr.t("Statut: %s", h.advocateStatus))), null));
        }
        if ("FILED".equals(h.status)) {
            items.add(button(DeskActionStyle.icon(
                    Tr.t("Deschide ședința"), "parole-open:" + h.id), "parole-open:" + h.id));
        } else if ("HEARING".equals(h.status)) {
            items.add(button(DeskActionStyle.icon(
                    Tr.t("Eliberează"), "parole-decide-paroled:" + h.id),
                    "parole-decide-paroled:" + h.id));
            items.add(button(DeskActionStyle.icon(
                    Tr.t("Eliberare cu cauțiune"), "parole-decide-conditional:" + h.id),
                    "parole-decide-conditional:" + h.id));
            items.add(button(DeskActionStyle.icon(
                    Tr.t("Respinge"), "parole-decide-denied:" + h.id),
                    "parole-decide-denied:" + h.id));
        }
        return DeskLayout.grid(Tr.t("Dosar %s", h.id),
                new DeskIcon("straja:seal_stamp", Tr.t("Ședința"),
                        List.of(Tr.t("Faptele dosarului și decizia."))),
                items, 0, true);
    }

    // ---------- army ----------

    /** The unit card: roster, readiness and the next operation countdown. */
    static DeskPage armyStatus(ArmyUnit unit, ArmyOperation nextOp,
                             String commanderName, long nowMs) {
        var items = new ArrayList<DeskButton>();
        if (unit == null) {
            return DeskLayout.info(Tr.t("Armata stației"),
                    new DeskIcon("straja:baton", Tr.t("Nicio unitate"),
                            List.of(Tr.t("Încă nu s-a organizat o unitate"), Tr.t("militară la această "
                                    + "stație."))),
                    true);
        }
        items.add(button(new DeskIcon("straja:baton", unit.name,
                List.of(Tr.t("Comandant: %s", bounded(commanderName, 24)),
                        Tr.t("Membri: %s", unit.ensureMembers().size()),
                        Tr.t("Pregătire: %s/100", unit.readiness))), null));
        items.add(button(new DeskIcon("straja:order_book", Tr.t("Operații"),
                List.of(Tr.t("Reușite: %s", unit.operationsCompleted),
                        Tr.t("Ratate: %s", unit.operationsFailed))), null));
        if (nextOp == null) {
            items.add(button(new DeskIcon("minecraft:paper", Tr.t("Nicio operație programată"),
                    List.of(Tr.t("Următoarea se planifică singură —"), Tr.t("revino în scurt timp."))), null));
        } else if (nextOp.status == ArmyOperation.Status.ACTIVE) {
            items.add(button(new DeskIcon("straja:alarm_whistle",
                    Tr.t("În desfășurare: %s", nextOp.kind.label()),
                    List.of(Tr.t("Prezenți: %s/%s", nextOp.ensureParticipants().size(),
                            nextOp.ensureSignups().size()),
                            Tr.t("Prezintă-te la comandant!"))), null));
        } else {
            long minutes = Math.max(0, (nextOp.scheduledStart - nowMs) / 60_000L);
            items.add(button(new DeskIcon("minecraft:clock",
                    Tr.t("Programată: %s", nextOp.kind.label()),
                    List.of(Tr.t("Start în %s min", minutes),
                            Tr.t("Înscriși: %s", nextOp.ensureSignups().size()))), null));
        }
        return DeskLayout.grid(Tr.t("Armata — %s", unit.name),
                new DeskIcon("straja:baton", Tr.t("Statutul unității"),
                        List.of(Tr.t("Unitatea stației și operația curentă."))),
                items, 0, true);
    }

    /** Past operations, one tile each — the unit's public record. */
    static DeskPage armyHistory(List<ArmyOperation> ops, int page) {
        var items = new ArrayList<DeskButton>();
        if (ops != null) {
            for (ArmyOperation op : ops) {
                if (op == null) continue;
                boolean won = op.status == ArmyOperation.Status.COMPLETED;
                var lore = new ArrayList<String>();
                if (op.resultNote != null && !op.resultNote.isBlank()) {
                    lore.addAll(DeskLayout.wrapLore(op.resultNote, DeskLayout.LORE_WRAP));
                }
                if (op.awardedBlocks > 0) lore.add(Tr.t("+%s blocuri", op.awardedBlocks));
                items.add(button(new DeskIcon(
                        won ? "minecraft:lime_dye" : "minecraft:red_dye",
                        op.kind.label() + " — " + (won ? Tr.t("reușită") : Tr.t("ratată")),
                        List.copyOf(lore)), null));
            }
        }
        if (items.isEmpty()) {
            items.add(button(new DeskIcon("minecraft:paper", Tr.t("Istoric gol"),
                    List.of(Tr.t("Prima operație e în desfășurare"), Tr.t("sau în planificare."))), null));
        }
        return DeskLayout.grid(Tr.t("Armata — istoric"),
                new DeskIcon("straja:order_book", Tr.t("Ultimele operații"),
                        List.of(Tr.t("Registrul public al unității."))),
                items, page, true);
    }

    // ---------- trades / dispatch / v2 ----------

    /**
     * The guild enrolment grid — one tile per registered profession, each
     * opening the join-request form; a pending request renders as an info tile.
     */
    static DeskPage trades(List<String> professions, String pendingRequestId) {
        var items = new ArrayList<DeskButton>();
        if (professions != null) {
            for (String profession : professions) {
                if (profession == null || profession.isBlank()) continue;
                items.add(button(DeskActionStyle.icon(
                        Tr.t("Meseria %s", profession.toLowerCase(java.util.Locale.ROOT)),
                        "trades-enroll:" + profession), "trades-enroll:" + profession));
            }
        }
        if (pendingRequestId != null && !pendingRequestId.isBlank()) {
            items.add(button(new DeskIcon("minecraft:clock",
                    Tr.t("Cerere în așteptare: %s", pendingRequestId),
                    List.of(Tr.t("Comisarul o semnează la birou."))), null));
        }
        if (items.isEmpty()) {
            items.add(button(new DeskIcon("minecraft:paper",
                    Tr.t("Nicio meserie activă"),
                    List.of(Tr.t("Generatorii de meserii sunt opriți."))), null));
        }
        return DeskLayout.grid(Tr.t("Meserii"),
                new DeskIcon("minecraft:book", Tr.t("Gilda meseriilor"),
                        List.of(Tr.t("Alege o meserie — formularul se deschide."))),
                items, 0, true);
    }

    /**
     * The dispatch board: one info tile per call, and for OPEN calls the
     * accept/decline pair — the same one-click verbs the chat board emits.
     */
    static DeskPage dispatch(List<DispatchCall> calls) {
        var items = new ArrayList<DeskButton>();
        if (calls != null) {
            for (DispatchCall call : calls) {
                if (call == null) continue;
                boolean open = "OPEN".equals(call.status);
                var lore = new ArrayList<String>();
                lore.add(Tr.t("Severitate: %s", call.severity));
                lore.add(open ? Tr.t("Deschis (%s)", call.band)
                        : Tr.t("Preluat de %s", call.acceptedByName));
                if (call.subjectName != null && !call.subjectName.isBlank()) {
                    lore.add(Tr.t("Subiect: %s", call.subjectName));
                }
                if (call.placeLabel != null && !call.placeLabel.isBlank()) {
                    lore.add(Tr.t("Loc: %s", call.placeLabel));
                }
                items.add(button(new DeskIcon("straja:alarm_whistle",
                        call.id + " — " + bounded(call.title, 26),
                        List.copyOf(lore)), null));
                if (open) {
                    items.add(button(DeskActionStyle.icon(Tr.t("Preia %s", call.id),
                            "dispatch-accept:" + call.id), "dispatch-accept:" + call.id));
                    items.add(button(DeskActionStyle.icon(Tr.t("Refuză %s", call.id),
                            "dispatch-decline:" + call.id), "dispatch-decline:" + call.id));
                }
            }
        }
        if (items.isEmpty()) {
            items.add(button(new DeskIcon("minecraft:paper", Tr.t("Tabloul e gol"),
                    List.of(Tr.t("Liniște pe teren."))), null));
        }
        return DeskLayout.grid(Tr.t("Dispecerat"),
                new DeskIcon("straja:alarm_whistle", Tr.t("Apeluri"),
                        List.of(Tr.t("Apelurile deschise așteaptă o echipă."))),
                items, 0, true);
    }

    /** A freshly published professional offer — one claim tile. */
    static DeskPage v2Offer(String missionId, String objective) {
        var items = new ArrayList<DeskButton>();
        items.add(button(new DeskIcon("straja:mission_carnet", Tr.t("Ofertă %s", missionId),
                DeskLayout.wrapLore(objective == null ? "" : objective, DeskLayout.LORE_WRAP)),
                null));
        items.add(button(DeskActionStyle.icon(Tr.t("Acceptă"), "v2-mission-claim:" + missionId),
                "v2-mission-claim:" + missionId));
        return DeskLayout.grid(Tr.t("Ofertă profesională"),
                new DeskIcon("straja:mission_carnet", Tr.t("Comanda zilei"),
                        List.of(Tr.t("Publicată pentru tine — o poți revendica acum."))),
                items, 0, true);
    }

    // ---------- custody-shift boards ----------

    /**
     * Active hunts: one info tile per pursuit plus, for senior officers, the
     * call-off verb — rank re-verifies inside the service on the click.
     */
    static DeskPage manhuntBoard(List<ManhuntRecord> hunts, boolean senior, long nowMs) {
        var items = new ArrayList<DeskButton>();
        if (hunts != null) {
            for (ManhuntRecord h : hunts) {
                if (h == null) continue;
                long left = Math.max(0, h.coolAt - nowMs) / 60_000L;
                var lore = new ArrayList<String>();
                lore.add(Tr.t("%s — ~%s min până la mandat", com.dwurdy.straja.application.service.ManhuntService.runnerCount(h), left));
                if (h.originLabel != null && !h.originLabel.isBlank()) {
                    lore.addAll(DeskLayout.wrapLore(Tr.t("Origine: %s", h.originLabel),
                            DeskLayout.LORE_WRAP));
                }
                var names = new StringBuilder();
                for (ManhuntRecord.Runner r : h.runners) {
                    if (r == null) continue;
                    if (names.length() > 0) names.append(", ");
                    names.append(r.name);
                    if (names.length() > 30) break;
                }
                if (names.length() > 0) lore.add(Tr.t("Ținte: %s", bounded(names.toString(), 34)));
                items.add(button(new DeskIcon("straja:alarm_whistle",
                        Tr.t("%s — vânătoare activă", h.id),
                        List.copyOf(lore)), null));
                if (senior) {
                    items.add(button(DeskActionStyle.icon(
                            Tr.t("Oprește vânătoarea %s", h.id),
                            "manhunt-calloff:" + h.id), "manhunt-calloff:" + h.id));
                }
            }
        }
        if (items.isEmpty()) {
            items.add(button(new DeskIcon("minecraft:paper", Tr.t("Nicio vânătoare"),
                    List.of(Tr.t("Liniște — niciun dosar activ."))), null));
        }
        return DeskLayout.grid(Tr.t("Panou vânători"),
                new DeskIcon("straja:alarm_whistle", Tr.t("Vânători active"),
                        List.of(Tr.t("Urmăririle în desfășurare."), Tr.t("Un ofițer senior le poate opri."))),
                items, 0, true);
    }

    /**
     * Live transfer rides: route and escorts as info; ORDERED rides offer
     * join to every on-duty guard and pickup to their escorts; seniors get
     * the cancel verb.
     */
    static DeskPage transferBoard(List<TransferRecord> rides, String viewerUuid,
                                  boolean senior, long nowMs) {
        var items = new ArrayList<DeskButton>();
        if (rides != null) {
            for (TransferRecord t : rides) {
                if (t == null) continue;
                var lore = new ArrayList<String>();
                lore.add(t.prisonerName + " → " + t.destLabel);
                lore.add(Tr.t("Statut: %s — escorte %s", t.status, t.escorts.size()));
                if ("ORDERED".equals(t.status)) {
                    long left = Math.max(0, t.escortDeadlineAt - nowMs) / 60_000L;
                    lore.add(Tr.t("Preluare în ~%s min sau se întoarce.", left));
                }
                items.add(button(new DeskIcon("straja:cuffs",
                        Tr.t("%s — transfer", t.id),
                        List.copyOf(lore)), null));
                if ("ORDERED".equals(t.status)) {
                    items.add(button(DeskActionStyle.icon(
                            Tr.t("Alătură-te escortei %s", t.id),
                            "transfer-join:" + t.id), "transfer-join:" + t.id));
                    if (viewerUuid != null && t.escort(viewerUuid) != null) {
                        items.add(button(DeskActionStyle.icon(
                                Tr.t("Ia lanțul %s", t.id),
                                "transfer-pickup:" + t.id), "transfer-pickup:" + t.id));
                    }
                }
                if (senior) {
                    items.add(button(DeskActionStyle.icon(
                            Tr.t("Anulează transferul %s", t.id),
                            "transfer-cancel:" + t.id), "transfer-cancel:" + t.id));
                }
            }
        }
        if (items.isEmpty()) {
            items.add(button(new DeskIcon("minecraft:paper", Tr.t("Niciun transfer"),
                    List.of(Tr.t("Liniște — nicio cursă în desfășurare."))), null));
        }
        return DeskLayout.grid(Tr.t("Panou transferuri"),
                new DeskIcon("straja:cuffs", Tr.t("Curse în desfășurare"),
                        List.of(Tr.t("Deținuți mutați între unități."), Tr.t("Escortele îi preiau de aici."))),
                items, 0, true);
    }

    /**
     * The public bounty board: every ACTIVE bounty as an info tile; seniors
     * get the cancel verb; posting rides a separate form row on the desk.
     */
    static DeskPage bountyBoard(List<BountyRecord> records, boolean senior, long nowMs) {
        var items = new ArrayList<DeskButton>();
        if (records != null) {
            for (BountyRecord r : records) {
                if (r == null) continue;
                long leftH = Math.max(1, (r.expiresAt - nowMs) / 3_600_000L);
                var lore = new ArrayList<String>();
                lore.add(Tr.t("%s unități — expiră în %sh", r.amount, leftH));
                if (r.reason != null && !r.reason.isBlank()) {
                    lore.addAll(DeskLayout.wrapLore(Tr.t("Motiv: %s", r.reason),
                            DeskLayout.LORE_WRAP));
                }
                lore.add(Tr.t("Oferită de %s", r.postedBy));
                items.add(button(new DeskIcon("straja:fine_notice",
                        r.id + " — " + bounded(r.targetName, 24),
                        List.copyOf(lore)), null));
                if (senior) {
                    items.add(button(DeskActionStyle.icon(
                            Tr.t("Retrage recompensa %s", r.id),
                            "bounty-cancel:" + r.id), "bounty-cancel:" + r.id));
                }
            }
        }
        if (items.isEmpty()) {
            items.add(button(new DeskIcon("minecraft:paper", Tr.t("Nicio recompensă"),
                    List.of(Tr.t("Tabloul e gol — nimeni căutat"), Tr.t("pe recompensă acum."))), null));
        }
        return DeskLayout.grid(Tr.t("Panou recompense"),
                new DeskIcon("straja:fine_notice", Tr.t("Recompense active"),
                        List.of(Tr.t("Capturile se plătesc la predare."), Tr.t("Orice jucător poate "
                                + "captura."))),
                items, 0, true);
    }

    // ---------- helpers ----------

    private static DeskButton button(DeskIcon icon, String actionId) {
        // Slot is assigned by DeskLayout.grid — the wire contract only sees
        // the placed index, so the builder keeps slot 0 as a placeholder.
        return new DeskButton(0, icon, actionId);
    }

    static String checkLabel(String key) {
        return switch (key == null ? "" : key) {
            case "custody" -> Tr.t("custodie");
            case "standing" -> Tr.t("reputație");
            case "served" -> Tr.t("timp ispășit");
            case "debts" -> Tr.t("datorii");
            case "clean" -> Tr.t("cazier curat");
            case "cooldown" -> Tr.t("așteptare refuz");
            default -> Tr.t("dosar liber");
        };
    }

    private static String bounded(String text, int max) {
        if (text == null) return "";
        return text.length() <= max ? text : text.substring(0, Math.max(0, max - 1)) + "…";
    }
}
