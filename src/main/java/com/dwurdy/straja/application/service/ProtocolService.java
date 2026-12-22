package com.dwurdy.straja.application.service;

import com.dwurdy.straja.application.StrajaContext;
import com.dwurdy.straja.application.port.out.PlayerGateway;
import com.dwurdy.straja.application.port.out.ProtocolRepository;
import com.dwurdy.straja.domain.model.Cell;
import com.dwurdy.straja.domain.model.AuditResults;
import com.dwurdy.straja.domain.model.CheckpointMode;
import com.dwurdy.straja.domain.model.CrossingDirection;
import com.dwurdy.straja.domain.model.Fine;
import com.dwurdy.straja.domain.model.FineStore;
import com.dwurdy.straja.domain.model.ItemSpec;
import com.dwurdy.straja.domain.model.LaborCampRecord;
import com.dwurdy.straja.domain.model.LawBounds;
import com.dwurdy.straja.domain.model.LawCheckpointRecord;
import com.dwurdy.straja.domain.model.LawCheckpointStore;
import com.dwurdy.straja.domain.model.ProtocolStore;
import com.dwurdy.straja.domain.model.PushbackPoint;
import com.dwurdy.straja.domain.model.Rank;
import com.dwurdy.straja.domain.model.StoragePoint;
import com.dwurdy.straja.domain.model.Tr;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import com.dwurdy.straja.domain.model.AuditActions;

/**
 * #242 guided tester protocol. A written-book walkthrough of every tester-
 * facing surface: the tester enrolls with {@code /straja protocol start},
 * receives the dossier cover, and advances chapter by chapter with
 * {@code next}; each chapter hands a book whose steps name the action and
 * the expected result. Progress persists per-uuid across relogs.
 *
 * <p>The run is solo-completeable: scripted beats play the state (a fine
 * lands on the tester, a rank is granted, a "friend" is emulated through the
 * tester paying the suspect's debt directly), and a joined fake player —
 * {@link ActorSpawner} — plays the suspect for the custody and bounty
 * chapters. Everything the protocol grants is test-build material: coins
 * minted for the kit, a fake suspect, a rank grant — which is why the
 * surface needs operator rights (or {@code protocol.enabled} for non-op
 * testers). {@link #ensureFixtures} provisions a missing gate/cell/camp
 * around the tester, so a fresh world needs no manual setup.
 *
 * <p>Hooks run once per chapter per tester (the {@code hooksDone} bitmask):
 * re-reading a chapter via {@code back} + {@code next} never re-issues a
 * scripted fine or re-grants rank.
 */
public final class ProtocolService {

    /** Minecraft-side fake-suspect plumbing; unit tests substitute a fake. */
    public interface ActorSpawner {
        /** Joins a fake player near the anchor; returns its uuid or null. */
        UUID spawn(PlayerGateway anchor, String name);
        void dismiss(UUID actorUuid);
    }

    private static final int CHAPTER_COUNT = 9;
    /** Coins minted for the fine-payment chapter. */
    private static final int FINE_KIT = 64;
    /** Coins minted so the tester can contribute to the suspect's debt. */
    private static final int DEBT_KIT = 128;
    /** The scripted fine landing on the tester in chapter 3. */
    private static final int TESTER_FINE = 32;
    /** The scripted fine landing on the suspect in chapter 6. */
    private static final int SUSPECT_FINE = 96;
    /** Chapter 7 suggestion for the bounty the tester posts. */
    private static final int BOUNTY_SUGGESTED = 128;

    private final StrajaContext ctx;
    private final ProtocolRepository repo;
    private final PlayerService players;
    private final AuditService audit;
    private PrisonService prison;
    private ActorSpawner spawner;

    public ProtocolService(StrajaContext ctx, ProtocolRepository repo,
                           PlayerService players, AuditService audit) {
        this.ctx = ctx;
        this.repo = repo;
        this.players = players;
        this.audit = audit;
    }

    public void usePrison(PrisonService prison) { this.prison = prison; }
    public void useSpawner(ActorSpawner spawner) { this.spawner = spawner; }

    private long now() { return ctx.clock().nowMillis(); }

    private static String uuid(PlayerGateway p) {
        return p == null || p.uuid() == null ? "" : p.uuid().toString();
    }

    private ProtocolStore store() {
        ProtocolStore store = repo.read();
        store.ensureTesters();
        return store;
    }

    // ------------------------------------------------------------ commands

    /** Enrolls the tester and issues the dossier cover. */
    public void start(PlayerGateway tester) {
        if (!enabled(tester)) return;
        ProtocolStore store = store();
        ProtocolStore.Entry entry = store.find(uuid(tester));
        if (entry != null && !entry.finished) {
            tell(tester, "straja.protocol.already_running",
                    entry.chapter + 1, CHAPTER_COUNT + 1);
            issueCurrent(tester, entry.chapter);
            return;
        }
        ensureFixtures(tester);
        entry = store.enroll(uuid(tester), tester.name(), now());
        repo.write(store);
        audit.record(AuditActions.PROTOCOL_START, tester.name(), uuid(tester), "", "", AuditResults.OK,
                "dossier issued");
        issueCover(tester);
        tell(tester, "straja.protocol.started");
    }

    private void issueCurrent(PlayerGateway tester, int chapterIndex) {
        if (chapterIndex == 0) issueCover(tester);
        else issueChapterBook(tester, chapterIndex);
    }

    /** Chat status card: progress bar + current chapter objective. */
    public void status(PlayerGateway tester) {
        if (!enabled(tester)) return;
        ProtocolStore.Entry entry = store().find(uuid(tester));
        if (entry == null) { tell(tester, "straja.protocol.not_enrolled"); return; }
        if (entry.finished) { tell(tester, "straja.protocol.already_finished"); return; }
        StringBuilder bar = new StringBuilder();
        for (int i = 0; i <= CHAPTER_COUNT; i++) bar.append(i < entry.chapter ? '█' : '░');
        tester.tell(Tr.t("§6§lSTRAJA PROTOCOL §r§7- Chapter %s/%s §8[%s]", entry.chapter, CHAPTER_COUNT,
                bar));
        Chapter chapter = CHAPTERS.get(entry.chapter);
        tester.tell("§f" + Tr.t(chapter.title) + "§7 — " + Tr.t(chapter.objective));
        tester.tell(Tr.t("§7Go on with §f/straja protocol next§7, repeat the chapter with §f/straja protocol "
                + "back§7."));
    }

    /** Completes the current chapter, issues the next chapter's book. */
    public void next(PlayerGateway tester) {
        if (!enabled(tester)) return;
        ProtocolStore store = store();
        ProtocolStore.Entry entry = store.find(uuid(tester));
        if (entry == null) { tell(tester, "straja.protocol.not_enrolled"); return; }
        if (entry.finished) { tell(tester, "straja.protocol.already_finished"); return; }
        if (entry.chapter > CHAPTER_COUNT) {
            finish(tester, entry, store);
            return;
        }
        entry.chapter++;
        entry.updatedAt = now();
        if (entry.chapter > CHAPTER_COUNT) {
            finish(tester, entry, store);
            return;
        }
        repo.write(store);
        runHook(tester, store, entry);
        issueChapterBook(tester, entry.chapter);
    }

    /** Re-issues the previous chapter's book; hooks never re-fire. */
    public void back(PlayerGateway tester) {
        if (!enabled(tester)) return;
        ProtocolStore store = store();
        ProtocolStore.Entry entry = store.find(uuid(tester));
        if (entry == null) { tell(tester, "straja.protocol.not_enrolled"); return; }
        if (entry.chapter <= 0) { tell(tester, "straja.protocol.at_cover"); return; }
        entry.chapter--;
        entry.updatedAt = now();
        repo.write(store);
        issueCurrent(tester, entry.chapter);
    }

    /** Leaves the protocol: dismisses the suspect and purges its records. */
    public void stop(PlayerGateway tester) {
        if (!enabled(tester)) return;
        ProtocolStore store = store();
        ProtocolStore.Entry entry = store.find(uuid(tester));
        if (entry == null) { tell(tester, "straja.protocol.not_enrolled"); return; }
        teardown(tester, entry);
        store.testers.remove(uuid(tester));
        repo.write(store);
        audit.record(AuditActions.PROTOCOL_STOP, tester.name(), uuid(tester), "", "", AuditResults.OK,
                "stopped at chapter " + entry.chapter);
        tell(tester, "straja.protocol.stopped");
    }

    /** Back to the cover without losing the enrollment slot. */
    public void reset(PlayerGateway tester) {
        if (!enabled(tester)) return;
        ProtocolStore store = store();
        ProtocolStore.Entry entry = store.find(uuid(tester));
        if (entry == null) { tell(tester, "straja.protocol.not_enrolled"); return; }
        teardown(tester, entry);
        entry.chapter = 0;
        entry.finished = false;
        entry.hooksDone = 0;
        entry.updatedAt = now();
        repo.write(store);
        issueCover(tester);
        tell(tester, "straja.protocol.reset");
    }

    /** Manual suspect summon/dismiss (re-spawns a dead or wandered actor). */
    public void actor(PlayerGateway tester) {
        if (!enabled(tester)) return;
        ProtocolStore store = store();
        ProtocolStore.Entry entry = store.find(uuid(tester));
        if (entry == null) { tell(tester, "straja.protocol.not_enrolled"); return; }
        if (!entry.actorUuid.isEmpty()) {
            dismissActor(entry.actorUuid);
            entry.actorUuid = "";
            entry.updatedAt = now();
            repo.write(store);
            tell(tester, "straja.protocol.actor_dismissed");
            return;
        }
        spawnActor(tester, store, entry);
    }

    /** GameTest hygiene: forget tester rows matching a stale-fixture name. */
    public void purgeTesters(java.util.function.Predicate<String> staleName) {
        ProtocolStore store = store();
        store.testers.values().removeIf(e -> staleName.test(e.playerName));
        repo.write(store);
    }

    // ------------------------------------------------------------ chapters

    private record Chapter(String title, String objective, Hook hook, String[] pages) {}
    private enum Hook { NONE, FINE_TESTER, GRANT_RANK, SPAWN_ACTOR, FINE_ACTOR, PREP_BOUNTY }

    private static final List<Chapter> CHAPTERS = List.of(
            new Chapter(Tr.n("The case cover"), Tr.n("Read the rules of the protocol."), Hook.NONE,
                    new String[]{}),
            new Chapter(Tr.n("Orientation"), Tr.n("Discover the menu and the basic surfaces."), Hook.NONE,
                    new String[]{
                            Tr.n("1. Run §l/straja§r; the action menu opens.\n\n→ You see buttons for every surface "
                                    + "available to the player."),
                            Tr.n("2. Run §l/straja status§r.\n\n→ A status card: name, rank (civilian), any marks.\n\n3. "
                                    + "Run §l/straja rules§r.\n\n→ The rules are shown."),
                            Tr.n("If a step does not give the expected result, note the command + what happened.\n\n☑ "
                                    + "Done? §l/straja protocol next")}),
            new Chapter(Tr.n("The crossing point"), Tr.n("Test the checkpoint filter."), Hook.NONE,
                    new String[]{
                            Tr.n("1. Go to {gate} and cross with a clean inventory.\n\n→ The crossing is accepted "
                                    + "(PASS); a new entry appears in the register."),
                            Tr.n("2. Put a banned item in your inventory (a weapon, a confiscable item) and cross "
                                    + "again.\n\n→ You are turned back (DENY); the item is confiscated or returned to "
                                    + "storage."),
                            Tr.n("3. Check the inspection register.\n\n→ The two crossings appear as PASS and DENY, "
                                    + "with an inventory snapshot.\n\n☑ Done? §l/straja protocol next")}),
            new Chapter(Tr.n("The fine"), Tr.n("You receive and pay a fine."), Hook.FINE_TESTER,
                    new String[]{
                            Tr.n("The protocol just issued you a fine of {fine} coins and gave you an envelope of "
                                    + "coins to pay it."),
                            Tr.n("1. Check the notice and the fine: §l/straja debt§r or at the Receptionist.\n\n→ The "
                                    + "fine shows as unpaid, with its amount and reason."),
                            Tr.n("2. Pay: §l/straja debt pay <your_name> {fine}§r\n\n→ The coins leave your inventory; "
                                    + "the fine becomes PAID and you get a receipt.\n\n☑ Done? §l/straja protocol next")}),
            new Chapter(Tr.n("The career"), Tr.n("You become an officer and start a shift."), Hook.GRANT_RANK,
                    new String[]{
                            Tr.n("The protocol gave you the grade of Colonel and put you on duty (in production: sign "
                                    + "up at Reception + exam at the Instructor)."),
                            Tr.n("1. Run §l/straja status§r.\n\n→ The card shows your new rank and active shift.\n\n2. "
                                    + "Run §l/straja stop§r.\n\n→ The shift ends with a confirmation message."),
                            Tr.n("The next chapter puts you back on duty automatically; officers act while on duty.\n\n"
                                    + "☑ Done? §l/straja protocol next")}),
            new Chapter(Tr.n("The arrest"), Tr.n("Restrain and hand over the suspect."), Hook.SPAWN_ACTOR,
                    new String[]{
                            Tr.n("A fake suspect | \"{actor}\" | appeared next to you, and you received the restraint "
                                    + "tools: rope, handcuffs, head sack. (Lost the suspect? /straja protocol actor calls "
                                    + "them again.)"),
                            Tr.n("1. Tie {actor} with the rope (right-click them).\n\n→ The suspect is tied; the rope "
                                    + "only works on downed or surrendered targets; the next chapter shows it."),
                            Tr.n("2. Drag them through {intake}.\n\n→ At the gate, {actor} is arrested automatically: "
                                    + "arrest record, inventory confiscated into chests, cell.\n\n☑ Done? §l/straja protocol "
                                    + "next")}),
            new Chapter(Tr.n("The debt"), Tr.n("Follow the levy and the payment of the debt."), Hook.FINE_ACTOR,
                    new String[]{
                            Tr.n("The suspect received a fine of {suspect_fine} and carries coins; on arrest, the "
                                    + "state seizes them for the debt."),
                            Tr.n("1. Hand {actor} over again at {intake} if they escaped.\n\n→ The levy empties their "
                                    + "coins into the fine first; they receive a receipt book."),
                            Tr.n("2. Look it up: §l/straja debt {actor}§r; see the balance and the contributions.\n\n3. "
                                    + "Contribute as “a friend”: §l/straja debt pay {actor} 50§r (you were given coins).\n\n"
                                    + "→ Your payment appears in the ledger; {actor} is notified through a book."),
                            Tr.n("4. Release them from the cell.\n\n→ If the debt is above the threshold, the release "
                                    + "is blocked; transfer to the camp or refusal, with a “Release refused” notice.\n\n☑ "
                                    + "Done? §l/straja protocol next")}),
            new Chapter(Tr.n("The manhunt"), Tr.n("Post a bounty and deliver the fugitive."), Hook.PREP_BOUNTY,
                    new String[]{
                            Tr.n("The suspect was released and marked as surrendered; ready for the hunt."),
                            Tr.n("1. Post it: §l/straja bounty post {actor} {bounty} \"test protocol\"§r\n\n→ The bounty "
                                    + "is active and a linked BOLO appears (wanted on sight)."),
                            Tr.n("2. Tie {actor} with the rope; they count as “surrendered” for 2 minutes.\n\n3. Drag "
                                    + "them through {intake}.\n\n→ The arrest on sight hands them over; the state pays you "
                                    + "the bounty (payment message)."),
                            Tr.n("4. {actor} owes 2× bail: anyone can pay it with §l/straja bail {actor}§r. Unpaid "
                                    + "for 24h → labor camp.\n\n☑ Done? §l/straja protocol next")}),
            new Chapter(Tr.n("The commission"), Tr.n("Go through the administration surfaces."), Hook.NONE,
                    new String[]{
                            Tr.n("These commands need admin rights; skip what you cannot run and note it."),
                            Tr.n("1. §l/straja audit§r; the action log: the arrest, the levy and the payments are "
                                    + "audited.\n\n2. §l/straja backup§r; a snapshot of the Straja data."),
                            Tr.n("3. Review the config: config/straja-server.toml; sections [bounty], [debt], "
                                    + "[protocol].\n\n→ Admin refusals also show what to do next.\n\n☑ Done? §l/straja "
                                    + "protocol next")}),
            new Chapter(Tr.n("The report"), Tr.n("Seal the test record."), Hook.NONE,
                    new String[]{
                            Tr.n("You covered: orientation, checkpoint, fine, career, arrest, debt, manhunt, "
                                    + "administration."),
                            Tr.n("For the report, note for each chapter:\n• what worked\n• what did NOT give the "
                                    + "expected result\n• the command + the exact message\n\nSend your notes to the Straja "
                                    + "team.\n\n☑ Seal it: §l/straja protocol next§r; the protocol ends.")})
    );

    // ------------------------------------------------------------ hooks

    /** Runs the chapter-entry scripted beat once (guarded by hooksDone). */
    private void runHook(PlayerGateway tester, ProtocolStore store,
                         ProtocolStore.Entry entry) {
        Chapter chapter = CHAPTERS.get(entry.chapter);
        int bit = 1 << entry.chapter;
        if ((entry.hooksDone & bit) != 0) return;
        entry.hooksDone |= bit;
        switch (chapter.hook) {
            case FINE_TESTER -> {
                issueProtocolFine(tester, uuid(tester), tester.name(), TESTER_FINE);
                ctx.currency().deposit(tester, FINE_KIT, "protocol_kit_fine");
            }
            case GRANT_RANK -> {
                var state = players.state(tester);
                state.rank = Rank.COLONEL.level();
                state.invited = true;
                state.duty = true;
                state.fired = false;
                state.suspended = false;
                state.resigned = false;
                players.save(tester.uuid(), state);
            }
            case SPAWN_ACTOR -> {
                // Restraint kit — the chapter's tools, no admin command needed.
                tester.give(ItemSpec.of("straja:rope", 1));
                tester.give(ItemSpec.of("straja:cuffs", 1));
                tester.give(ItemSpec.of("straja:head_sack", 1));
                spawnActor(tester, store, entry);
            }
            case FINE_ACTOR -> {
                if (!entry.actorUuid.isEmpty()) {
                    PlayerGateway actor = ctx.server().findPlayer(entry.actorUuid);
                    issueProtocolFine(tester, entry.actorUuid,
                            actor == null ? ctx.policies().protocolActorName : actor.name(),
                            SUSPECT_FINE);
                    ctx.currency().deposit(tester, DEBT_KIT, "protocol_kit_debt");
                }
            }
            case PREP_BOUNTY -> prepareBountyChapter(tester, entry);
            case NONE -> {}
        }
        entry.updatedAt = now();
        repo.write(store);
    }

    /** Ch7 setup: suspect must be free and surrender-flagged to be ropable. */
    private void prepareBountyChapter(PlayerGateway tester, ProtocolStore.Entry entry) {
        if (entry.actorUuid.isEmpty()) return;
        // Fresh surrender flag: the scripted "give up" the chapter book narrates.
        var bounties = ctx.bounties().read();
        bounties.surrenders.put(entry.actorUuid,
                now() + (long) ctx.policies().bountySurrenderSeconds * 1000L);
        ctx.bounties().write(bounties);
        // The suspect must be out of a cell to be capturable; keep the
        // release permissive — the tester-facing book covers the case where
        // it still sits in custody (admin release or fresh arrest exercise).
        if (prison != null) {
            PlayerGateway actor = ctx.server().findPlayer(entry.actorUuid);
            if (actor != null) prison.release(tester, actor, "protocol");
        }
    }

    private void issueProtocolFine(PlayerGateway issuer, String targetUuid,
                                   String targetName, int amount) {
        FineStore data = ctx.fines().read();
        Fine fine = new Fine();
        fine.id = data.nextFineId();
        fine.target = targetName;
        fine.targetUuid = targetUuid;
        fine.issuer = Tr.t("Commissariat (protocol)");
        fine.issuerUuid = uuid(issuer);
        fine.law = Tr.t("Test protocol");
        fine.description = Tr.t("Fine issued by the test protocol.");
        fine.amount = amount;
        fine.issuedAt = now();
        data.fines.add(fine);
        ctx.fines().write(data);
    }

    // ------------------------------------------------------------ actor

    private void spawnActor(PlayerGateway tester, ProtocolStore store,
                            ProtocolStore.Entry entry) {
        if (spawner == null) { tell(tester, "straja.protocol.actor_unavailable"); return; }
        UUID spawned = spawner.spawn(tester, ctx.policies().protocolActorName);
        if (spawned != null) {
            entry.actorUuid = spawned.toString();
            repo.write(store);
            tell(tester, "straja.protocol.actor_spawned", ctx.policies().protocolActorName);
        } else {
            tell(tester, "straja.protocol.actor_failed");
        }
    }

    private void dismissActor(String actorUuid) {
        if (spawner == null || actorUuid.isEmpty()) return;
        try { spawner.dismiss(UUID.fromString(actorUuid)); }
        catch (IllegalArgumentException badUuid) { /* corrupt entry — drop it anyway */ }
    }

    /** Dismisses the suspect and strips its leftover records from the stores. */
    private void teardown(PlayerGateway tester, ProtocolStore.Entry entry) {
        if (entry.actorUuid.isEmpty()) return;
        String actorUuid = entry.actorUuid;
        dismissActor(actorUuid);
        entry.actorUuid = "";
        var bounties = ctx.bounties().read();
        bounties.records.removeIf(r -> r != null && actorUuid.equals(r.targetUuid));
        bounties.surrenders.remove(actorUuid);
        ctx.bounties().write(bounties);
        var fines = ctx.fines().read();
        fines.fines.removeIf(f -> f != null && actorUuid.equals(f.targetUuid));
        ctx.fines().write(fines);
        var prisonData = ctx.prison().read();
        prisonData.sentences.removeIf(s -> s != null && actorUuid.equals(s.targetUuid));
        prisonData.waitlist.removeIf(w -> w != null && actorUuid.equals(w.targetUuid));
        prisonData.assignments.values().removeIf(a -> a != null && actorUuid.equals(a.targetUuid));
        ctx.prison().write(prisonData);
        var register = ctx.prisonerRegister().read();
        register.prisoners().values().removeIf(r -> actorUuid.equals(r.detaineeUuid));
        ctx.prisonerRegister().write(register);
    }

    // ------------------------------------------------------------ fixtures

    private static final String SITE_GATE = "protocol_gate";
    private static final String SITE_INTAKE = "protocol_intake";
    private static final String CELL_ID = "protocol_cell";
    private static final String CAMP_ID = "protocol_camp";

    /**
     * Zero-chore provisioning, run once at enrollment: whatever LAW fixture
     * the tester's dimension lacks, the protocol lays out around the tester —
     * a DENY walk-through gate (chapter 2's border crossing), an ARREST
     * intake lane (suspect delivery), a cell, and a labor camp. Pure store
     * records — the crossing pipeline is position-scanned, so no physical
     * structure is needed. A world that already has a working fixture of a
     * kind keeps it; nothing protocol_* is added.
     */
    private void ensureFixtures(PlayerGateway tester) {
        String dim = tester.dimension();
        int ax = (int) Math.floor(tester.x());
        int ay = (int) Math.floor(tester.y());
        int az = (int) Math.floor(tester.z());
        List<String> built = new ArrayList<>();

        LawCheckpointStore sites = ctx.lawCheckpoints().read();
        boolean sitesDirty = false;
        if (sites.checkpoint(SITE_GATE) == null && findSite(sites, dim, false) == null) {
            sites.put(siteRecord(SITE_GATE, Tr.t("The test gate"), dim,
                    CheckpointMode.DENY, ax, ay, az, 0));
            sitesDirty = true;
            built.add(Tr.t("%s §7(civil gate, ~4m east)", SITE_GATE));
        }
        if (sites.checkpoint(SITE_INTAKE) == null && findSite(sites, dim, true) == null) {
            sites.put(siteRecord(SITE_INTAKE, Tr.t("The arrest gate"), dim,
                    CheckpointMode.ARREST, ax, ay, az, 7));
            sitesDirty = true;
            built.add(Tr.t("%s §7(suspect intake, ~4m east, north lane)", SITE_INTAKE));
        }
        if (sitesDirty) ctx.lawCheckpoints().write(sites);

        var prisonData = ctx.prison().read();
        boolean hasCell = prisonData.cells.stream()
                .anyMatch(c -> c != null && dim.equals(c.dimension));
        if (!hasCell && prisonData.cell(CELL_ID) == null) {
            var cell = new Cell();
            cell.id = CELL_ID;
            cell.dimension = dim;
            cell.minX = ax - 9; cell.maxX = ax - 7;
            cell.minY = ay - 1; cell.maxY = ay + 2;
            cell.minZ = az - 3; cell.maxZ = az - 1;
            cell.doorX = ax - 8; cell.doorY = ay; cell.doorZ = az - 2;
            cell.createdAt = now();
            prisonData.cells.add(cell);
            ctx.prison().write(prisonData);
            built.add(Tr.t("%s §7(cell, ~8m west)", CELL_ID));
        }

        var camps = ctx.laborCamps().read();
        boolean hasCamp = camps.camps().values().stream()
                .anyMatch(c -> c != null && dim.equals(c.dimension));
        if (!hasCamp && camps.camp(CAMP_ID) == null) {
            var camp = new LaborCampRecord();
            camp.id = CAMP_ID;
            camp.name = Tr.t("Test camp");
            camp.dimension = dim;
            camp.boundary = LawBounds.of(dim, ax - 5, ay - 1, az - 18,
                    ax + 5, ay + 5, az - 12);
            camp.intakeSpawn = new StoragePoint(dim, ax, ay, az - 14);
            camp.releaseSpawn = new StoragePoint(dim, ax + 3, ay, az - 15);
            camp.dormitorySpawn = new StoragePoint(dim, ax - 3, ay, az - 15);
            camps.put(camp);
            ctx.laborCamps().write(camps);
            built.add(Tr.t("%s §7(camp, ~14m south)", CAMP_ID));
        }

        if (!built.isEmpty()) {
            tell(tester, "straja.protocol.fixtures", String.join("§7, ", built));
            audit.record(AuditActions.PROTOCOL_FIXTURES, tester.name(), uuid(tester), "", "",
                    AuditResults.OK, String.join("; ", built));
        }
    }

    /** Two adjacent inspection slabs 4 blocks east of the anchor + a pushback. */
    private static LawCheckpointRecord siteRecord(String id, String name, String dim,
                                                  CheckpointMode mode,
                                                  int ax, int ay, int az, int dz) {
        var site = new LawCheckpointRecord();
        site.id = id;
        site.name = name;
        site.dimension = dim;
        site.mode = mode;
        site.direction = CrossingDirection.BIDIRECTIONAL;
        site.stage1 = LawBounds.of(dim, ax + 3, ay - 1, az + dz - 2,
                ax + 6, ay + 3, az + dz + 2);
        site.stage2 = LawBounds.of(dim, ax + 7, ay - 1, az + dz - 2,
                ax + 9, ay + 3, az + dz + 2);
        site.pushback = PushbackPoint.at(dim, ax, ay, az + dz, -90f);
        site.normalize();
        return site;
    }

    /** First usable site of the requested mode in this dimension, else null. */
    private static LawCheckpointRecord findSite(LawCheckpointStore store,
                                                String dim, boolean arrest) {
        for (var site : store.checkpoints().values()) {
            if (site == null || !dim.equals(site.dimension)) continue;
            if (site.stage1 == null && site.stage2 == null) continue;
            if ((site.mode == CheckpointMode.ARREST) == arrest) return site;
        }
        return null;
    }

    /** Book placeholder: the usable site of the requested mode, with coords. */
    private String siteDesc(PlayerGateway tester, boolean arrest) {
        LawCheckpointStore sites = ctx.lawCheckpoints().read();
        var site = sites.checkpoint(arrest ? SITE_INTAKE : SITE_GATE);
        if (site == null) site = findSite(sites, tester.dimension(), arrest);
        if (site == null || site.stage1 == null) return Tr.t("the Straja checkpoint");
        var b = site.stage1;
        return "§f" + site.name + "§7 (x " + b.minX() + "…" + b.maxX()
                + ", z " + b.minZ() + "…" + b.maxZ() + ")";
    }

    // ------------------------------------------------------------ books

    private void issueCover(PlayerGateway tester) {
        List<String> pages = new ArrayList<>();
        pages.add(Tr.t("STRAJA PROTOCOL\n══════════════\n\nTEST RECORD\n\nThis record guides you through every "
                + "surface of the mod; one chapter, one book, one expected result at each step."));
        pages.add(Tr.t("HOW IT WORKS\n\n• /straja protocol: current state\n• /straja protocol next: next "
                + "chapter\n• /straja protocol back: reread the chapter\n• /straja protocol actor: call "
                + "the suspect\n• /straja protocol stop: abandon\n• /straja protocol reset: start from "
                + "zero"));
        pages.add(Tr.t("PREPARATION\n\nAt the start the protocol builds what your dimension is missing: the "
                + "civil gate, the arrest gate, the cell and the camp; a few blocks away from you.\n\n"
                + "Only requirement: OP (cheats on in singleplayer) or protocol.enabled on the "
                + "server.\n\nProgress survives a relog.\n\nSigned,\nThe Straja Commissariat"));
        tester.giveWrittenBook(Tr.t("Test record: Straja"), Tr.t("Straja Commissariat"), pages);
    }

    private void issueChapterBook(PlayerGateway tester, int chapterIndex) {
        Chapter chapter = CHAPTERS.get(chapterIndex);
        List<String> pages = new ArrayList<>();
        pages.add(Tr.t("STRAJA PROTOCOL\nChapter %s/%s\n══════════════\n\n%s\n\nGoal: %s", chapterIndex,
                CHAPTER_COUNT, Tr.t(chapter.title), Tr.t(chapter.objective)));
        String actorName = ctx.policies().protocolActorName;
        for (String page : chapter.pages) {
            String resolved = Tr.t(page).replace("{actor}", actorName)
                    .replace("{fine}", String.valueOf(TESTER_FINE))
                    .replace("{suspect_fine}", String.valueOf(SUSPECT_FINE))
                    .replace("{bounty}", String.valueOf(BOUNTY_SUGGESTED));
            if (resolved.contains("{gate}"))
                resolved = resolved.replace("{gate}", siteDesc(tester, false));
            if (resolved.contains("{intake}"))
                resolved = resolved.replace("{intake}", siteDesc(tester, true));
            pages.add(resolved);
        }
        tester.giveWrittenBook(Tr.t("Protocol: %s", Tr.t(chapter.title)), Tr.t("Straja Commissariat"), pages);
    }

    private void finish(PlayerGateway tester, ProtocolStore.Entry entry,
                        ProtocolStore store) {
        entry.finished = true;
        entry.updatedAt = now();
        repo.write(store);
        teardown(tester, entry);
        audit.record(AuditActions.PROTOCOL_FINISH, tester.name(), uuid(tester), "", "", AuditResults.OK,
                "completed in " + (now() - entry.startedAt) + "ms");
        List<String> pages = new ArrayList<>();
        pages.add(Tr.t("STRAJA PROTOCOL\n══════════════\n\nRECORD CLOSED\n\nAll 9 chapters are done. The seal of "
                + "the Commissariat confirms the full run."));
        pages.add(Tr.t("Send your report with:\n• the chapters that gave the expected results\n• the "
                + "deviations you saw (command + exact message)\n• any missing book or notice\n\nThank "
                + "you for testing.\n\nThe Straja Commissariat"));
        tester.giveWrittenBook(Tr.t("Record closed: Straja"), Tr.t("Straja Commissariat"), pages);
        tell(tester, "straja.protocol.finished");
    }

    // ------------------------------------------------------------ helpers

    /**
     * Test surface, not a cheat: operators (or the singleplayer host with
     * cheats on — {@code isOp} covers both) and commissioners may always run
     * it. The {@code protocol.enabled} flag additionally opens it to non-op
     * testers on a dedicated server without hand-editing ops.json.
     */
    private boolean enabled(PlayerGateway tester) {
        if (ctx.policies().protocolEnabled || tester.isOp()
                || players.isCommissioner(tester)) return true;
        tell(tester, "straja.protocol.disabled");
        return false;
    }

    private void tell(PlayerGateway p, String key, Object... args) {
        p.tellKey(key, args);
    }
}
