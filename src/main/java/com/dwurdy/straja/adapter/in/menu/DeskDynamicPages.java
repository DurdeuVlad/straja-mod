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
                lore.add(check.ok() ? Tr.t("Met.") : Tr.t("Not met yet."));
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
                        Tr.t("Request parole"), "parole-file"), "parole-file"));
                items.add(button(DeskActionStyle.icon(
                        Tr.t("Contest the sentence"), "parole-appeal"), "parole-appeal"));
            }
            if (!surface.pendingId().isEmpty()) {
                items.add(button(new DeskIcon("straja:seal_stamp",
                        Tr.t("Case %s: %s", surface.pendingId(), surface.pendingKind()),
                        List.of(Tr.t("Filed, waiting for the hearing."))), null));
            }
            if (!surface.pendingId().isEmpty()
                    && !"AGREED".equals(surface.advocateStatus())) {
                items.add(button(DeskActionStyle.icon(
                        Tr.t("Name an advocate"), "parole-advocate"), "parole-advocate"));
            }
            if (!surface.conditionalId().isEmpty()) {
                items.add(button(DeskActionStyle.icon(
                        Tr.t("Pay bail (%s credits)", surface.bailAmount()),
                        "parole-settle"), "parole-settle"));
            }
            if (surface.parolee()) {
                items.add(button(DeskActionStyle.icon(
                        Tr.t("Report in (check-in)"), "parole-checkin"), "parole-checkin"));
            }
        }
        return DeskLayout.grid(Tr.t("Parole: status"),
                new DeskIcon("straja:official_document", Tr.t("Your status"),
                        List.of(Tr.t("What counts toward your release."))),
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
                    lore.addAll(DeskLayout.wrapLore(Tr.t("Reason: %s", h.reason), DeskLayout.LORE_WRAP));
                }
                if (h.objections > 0) lore.add(Tr.t("Objections: %s", h.objections));
                items.add(button(new DeskIcon("straja:seal_stamp",
                        h.id + " · " + bounded(h.prisonerName, 24),
                        List.copyOf(lore)), "parole-review:" + h.id));
            }
        }
        if (items.isEmpty()) {
            items.add(button(new DeskIcon("minecraft:paper",
                    Tr.t("No case waiting"),
                    List.of(Tr.t("The docket is empty: all quiet."))), null));
        }
        return DeskLayout.grid(Tr.t("Release cases"),
                new DeskIcon("straja:order_book", Tr.t("Today's docket"),
                        List.of(Tr.t("These cases are waiting for a hearing."), Tr.t("Open a case for details."))),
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
            return DeskLayout.info(Tr.t("Case gone"),
                    new DeskIcon("minecraft:barrier", Tr.t("Case closed"),
                            List.of(Tr.t("The case no longer exists"), Tr.t("or was already decided."))),
                    true);
        }
        items.add(button(new DeskIcon("straja:seal_stamp",
                h.id + " · " + h.kind + " · " + h.status,
                List.of(Tr.t("Prisoner: %s", bounded(h.prisonerName, 30)))), null));
        if (h.reason != null && !h.reason.isBlank()) {
            items.add(button(new DeskIcon("minecraft:paper", Tr.t("Reason"),
                    DeskLayout.wrapLore(h.reason, DeskLayout.LORE_WRAP)), null));
        }
        if ("HEARING".equals(h.status)) {
            long left = Math.max(0, (h.objectionUntil - nowMs) / 60_000L);
            items.add(button(new DeskIcon("minecraft:clock",
                    Tr.t("Objection window: %s min", left),
                    List.of(Tr.t("Objections received: %s", h.objections),
                            left > 0 ? Tr.t("The decision unlocks when the window ends.")
                                    : Tr.t("The window has closed; you may decide."))), null));
        }
        if (h.advocateName != null && !h.advocateName.isBlank()) {
            items.add(button(new DeskIcon("straja:identity_card",
                    Tr.t("Advocate: %s", bounded(h.advocateName, 24)),
                    List.of(Tr.t("Status: %s", h.advocateStatus))), null));
        }
        if ("FILED".equals(h.status)) {
            items.add(button(DeskActionStyle.icon(
                    Tr.t("Open the hearing"), "parole-open:" + h.id), "parole-open:" + h.id));
        } else if ("HEARING".equals(h.status)) {
            items.add(button(DeskActionStyle.icon(
                    Tr.t("Release"), "parole-decide-paroled:" + h.id),
                    "parole-decide-paroled:" + h.id));
            items.add(button(DeskActionStyle.icon(
                    Tr.t("Release on bail"), "parole-decide-conditional:" + h.id),
                    "parole-decide-conditional:" + h.id));
            items.add(button(DeskActionStyle.icon(
                    Tr.t("Reject"), "parole-decide-denied:" + h.id),
                    "parole-decide-denied:" + h.id));
        }
        return DeskLayout.grid(Tr.t("Case %s", h.id),
                new DeskIcon("straja:seal_stamp", Tr.t("The hearing"),
                        List.of(Tr.t("The facts of the case and the decision."))),
                items, 0, true);
    }

    // ---------- army ----------

    /** The unit card: roster, readiness and the next operation countdown. */
    static DeskPage armyStatus(ArmyUnit unit, ArmyOperation nextOp,
                             String commanderName, long nowMs) {
        var items = new ArrayList<DeskButton>();
        if (unit == null) {
            return DeskLayout.info(Tr.t("The station's army"),
                    new DeskIcon("straja:baton", Tr.t("No unit"),
                            List.of(Tr.t("No military unit has been"), Tr.t("formed at this station yet."))),
                    true);
        }
        items.add(button(new DeskIcon("straja:baton", unit.name,
                List.of(Tr.t("Commander: %s", bounded(commanderName, 24)),
                        Tr.t("Members: %s", unit.ensureMembers().size()),
                        Tr.t("Training: %s/100", unit.readiness))), null));
        items.add(button(new DeskIcon("straja:order_book", Tr.t("Operations"),
                List.of(Tr.t("Won: %s", unit.operationsCompleted),
                        Tr.t("Lost: %s", unit.operationsFailed))), null));
        if (nextOp == null) {
            items.add(button(new DeskIcon("minecraft:paper", Tr.t("No operation scheduled"),
                    List.of(Tr.t("The next one schedules itself,"), Tr.t("come back soon."))), null));
        } else if (nextOp.status == ArmyOperation.Status.ACTIVE) {
            items.add(button(new DeskIcon("straja:alarm_whistle",
                    Tr.t("Under way: %s", nextOp.kind.label()),
                    List.of(Tr.t("Present: %s/%s", nextOp.ensureParticipants().size(),
                            nextOp.ensureSignups().size()),
                            Tr.t("Report to the commander!"))), null));
        } else {
            long minutes = Math.max(0, (nextOp.scheduledStart - nowMs) / 60_000L);
            items.add(button(new DeskIcon("minecraft:clock",
                    Tr.t("Scheduled: %s", nextOp.kind.label()),
                    List.of(Tr.t("Starts in %s min", minutes),
                            Tr.t("Signed up: %s", nextOp.ensureSignups().size()))), null));
        }
        return DeskLayout.grid(Tr.t("Army: %s", unit.name),
                new DeskIcon("straja:baton", Tr.t("Unit status"),
                        List.of(Tr.t("The station's unit and its current operation."))),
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
                if (op.awardedBlocks > 0) lore.add(Tr.t("+%s more", op.awardedBlocks));
                items.add(button(new DeskIcon(
                        won ? "minecraft:lime_dye" : "minecraft:red_dye",
                        op.kind.label() + " — " + (won ? Tr.t("success") : Tr.t("failed")),
                        List.copyOf(lore)), null));
            }
        }
        if (items.isEmpty()) {
            items.add(button(new DeskIcon("minecraft:paper", Tr.t("No history"),
                    List.of(Tr.t("The first operation is under way"), Tr.t("or being planned."))), null));
        }
        return DeskLayout.grid(Tr.t("Army: history"),
                new DeskIcon("straja:order_book", Tr.t("Latest operations"),
                        List.of(Tr.t("The unit's public record."))),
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
                        Tr.t("Trade: %s", profession.toLowerCase(java.util.Locale.ROOT)),
                        "trades-enroll:" + profession), "trades-enroll:" + profession));
            }
        }
        if (pendingRequestId != null && !pendingRequestId.isBlank()) {
            items.add(button(new DeskIcon("minecraft:clock",
                    Tr.t("Request pending: %s", pendingRequestId),
                    List.of(Tr.t("The Commissioner signs it at the desk."))), null));
        }
        if (items.isEmpty()) {
            items.add(button(new DeskIcon("minecraft:paper",
                    Tr.t("No active trade"),
                    List.of(Tr.t("The trade generators are switched off."))), null));
        }
        return DeskLayout.grid(Tr.t("Trades"),
                new DeskIcon("minecraft:book", Tr.t("The trades guild"),
                        List.of(Tr.t("Choose a trade: its form will open."))),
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
                lore.add(Tr.t("Severity: %s", call.severity));
                lore.add(open ? Tr.t("Open (%s)", call.band)
                        : Tr.t("Taken by %s", call.acceptedByName));
                if (call.subjectName != null && !call.subjectName.isBlank()) {
                    lore.add(Tr.t("Subject: %s", call.subjectName));
                }
                if (call.placeLabel != null && !call.placeLabel.isBlank()) {
                    lore.add(Tr.t("Place: %s", call.placeLabel));
                }
                items.add(button(new DeskIcon("straja:alarm_whistle",
                        call.id + " — " + bounded(call.title, 26),
                        List.copyOf(lore)), null));
                if (open) {
                    items.add(button(DeskActionStyle.icon(Tr.t("Take %s", call.id),
                            "dispatch-accept:" + call.id), "dispatch-accept:" + call.id));
                    items.add(button(DeskActionStyle.icon(Tr.t("Refuse %s", call.id),
                            "dispatch-decline:" + call.id), "dispatch-decline:" + call.id));
                }
            }
        }
        if (items.isEmpty()) {
            items.add(button(new DeskIcon("minecraft:paper", Tr.t("The board is empty"),
                    List.of(Tr.t("All quiet out there."))), null));
        }
        return DeskLayout.grid(Tr.t("Dispatch"),
                new DeskIcon("straja:alarm_whistle", Tr.t("Calls"),
                        List.of(Tr.t("Open calls are waiting for a team."))),
                items, 0, true);
    }

    /** A freshly published professional offer — one claim tile. */
    static DeskPage v2Offer(String missionId, String objective) {
        var items = new ArrayList<DeskButton>();
        items.add(button(new DeskIcon("straja:mission_carnet", Tr.t("Offer %s", missionId),
                DeskLayout.wrapLore(objective == null ? "" : objective, DeskLayout.LORE_WRAP)),
                null));
        items.add(button(DeskActionStyle.icon(Tr.t("Accept"), "v2-mission-claim:" + missionId),
                "v2-mission-claim:" + missionId));
        return DeskLayout.grid(Tr.t("Professional offer"),
                new DeskIcon("straja:mission_carnet", Tr.t("Order of the day"),
                        List.of(Tr.t("Published for you: you can claim it now."))),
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
                lore.add(Tr.t("%s: ~%s min until the warrant", com.dwurdy.straja.application.service.ManhuntService.runnerCount(h), left));
                if (h.originLabel != null && !h.originLabel.isBlank()) {
                    lore.addAll(DeskLayout.wrapLore(Tr.t("Origin: %s", h.originLabel),
                            DeskLayout.LORE_WRAP));
                }
                var names = new StringBuilder();
                for (ManhuntRecord.Runner r : h.runners) {
                    if (r == null) continue;
                    if (names.length() > 0) names.append(", ");
                    names.append(r.name);
                    if (names.length() > 30) break;
                }
                if (names.length() > 0) lore.add(Tr.t("Targets: %s", bounded(names.toString(), 34)));
                items.add(button(new DeskIcon("straja:alarm_whistle",
                        Tr.t("%s: active manhunt", h.id),
                        List.copyOf(lore)), null));
                if (senior) {
                    items.add(button(DeskActionStyle.icon(
                            Tr.t("Stop manhunt %s", h.id),
                            "manhunt-calloff:" + h.id), "manhunt-calloff:" + h.id));
                }
            }
        }
        if (items.isEmpty()) {
            items.add(button(new DeskIcon("minecraft:paper", Tr.t("No manhunt"),
                    List.of(Tr.t("All quiet: no active case."))), null));
        }
        return DeskLayout.grid(Tr.t("Manhunt board"),
                new DeskIcon("straja:alarm_whistle", Tr.t("Active manhunts"),
                        List.of(Tr.t("Pursuits in progress."), Tr.t("A senior officer can stop them."))),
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
                lore.add(Tr.t("Status: %s: escorts %s", t.status, t.escorts.size()));
                if ("ORDERED".equals(t.status)) {
                    long left = Math.max(0, t.escortDeadlineAt - nowMs) / 60_000L;
                    lore.add(Tr.t("Pickup within ~%s min or they go back.", left));
                }
                items.add(button(new DeskIcon("straja:cuffs",
                        Tr.t("%s: transfer", t.id),
                        List.copyOf(lore)), null));
                if ("ORDERED".equals(t.status)) {
                    items.add(button(DeskActionStyle.icon(
                            Tr.t("Join escort %s", t.id),
                            "transfer-join:" + t.id), "transfer-join:" + t.id));
                    if (viewerUuid != null && t.escort(viewerUuid) != null) {
                        items.add(button(DeskActionStyle.icon(
                                Tr.t("Take chain %s", t.id),
                                "transfer-pickup:" + t.id), "transfer-pickup:" + t.id));
                    }
                }
                if (senior) {
                    items.add(button(DeskActionStyle.icon(
                            Tr.t("Cancel transfer %s", t.id),
                            "transfer-cancel:" + t.id), "transfer-cancel:" + t.id));
                }
            }
        }
        if (items.isEmpty()) {
            items.add(button(new DeskIcon("minecraft:paper", Tr.t("No transfer"),
                    List.of(Tr.t("All quiet: no transfer under way."))), null));
        }
        return DeskLayout.grid(Tr.t("Transfer board"),
                new DeskIcon("straja:cuffs", Tr.t("Transfers under way"),
                        List.of(Tr.t("Prisoners moving between units."), Tr.t("Escorts pick them up here."))),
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
                lore.add(Tr.t("%s coins: expires in %sh", r.amount, leftH));
                if (r.reason != null && !r.reason.isBlank()) {
                    lore.addAll(DeskLayout.wrapLore(Tr.t("Reason: %s", r.reason),
                            DeskLayout.LORE_WRAP));
                }
                lore.add(Tr.t("Offered by %s", r.postedBy));
                items.add(button(new DeskIcon("straja:fine_notice",
                        r.id + " — " + bounded(r.targetName, 24),
                        List.copyOf(lore)), null));
                if (senior) {
                    items.add(button(DeskActionStyle.icon(
                            Tr.t("Withdraw bounty %s", r.id),
                            "bounty-cancel:" + r.id), "bounty-cancel:" + r.id));
                }
            }
        }
        if (items.isEmpty()) {
            items.add(button(new DeskIcon("minecraft:paper", Tr.t("No bounty"),
                    List.of(Tr.t("The board is empty: nobody has"), Tr.t("a bounty on them now."))), null));
        }
        return DeskLayout.grid(Tr.t("Bounty board"),
                new DeskIcon("straja:fine_notice", Tr.t("Active bounties"),
                        List.of(Tr.t("Captures are paid on hand-over."), Tr.t("Any player can make a capture."))),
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
            case "custody" -> Tr.t("custody");
            case "standing" -> Tr.t("reputation");
            case "served" -> Tr.t("time served");
            case "debts" -> Tr.t("debts");
            case "clean" -> Tr.t("clean record");
            case "cooldown" -> Tr.t("refusal waiting period");
            default -> Tr.t("no open case");
        };
    }

    private static String bounded(String text, int max) {
        if (text == null) return "";
        return text.length() <= max ? text : text.substring(0, Math.max(0, max - 1)) + "…";
    }
}
