package com.dwurdy.straja.application.service;

import com.dwurdy.straja.application.StrajaContext;
import com.dwurdy.straja.domain.model.BoloRecord;
import com.dwurdy.straja.domain.model.BoloStatus;
import com.dwurdy.straja.domain.model.BoardingZone;
import com.dwurdy.straja.domain.model.CheckpointMode;
import com.dwurdy.straja.domain.model.CrossingOutcome;
import com.dwurdy.straja.domain.model.GateLane;
import com.dwurdy.straja.domain.model.InspectionLedgerEntry;
import com.dwurdy.straja.domain.model.LawBounds;
import com.dwurdy.straja.domain.model.LawCheckpointRecord;
import com.dwurdy.straja.domain.model.PrisonerRegisterRecord;
import com.dwurdy.straja.domain.model.PrisonerStatus;
import com.dwurdy.straja.domain.model.PushbackPoint;
import com.dwurdy.straja.domain.model.SnapshotItem;
import com.dwurdy.straja.domain.model.StoragePoint;
import com.dwurdy.straja.adapter.out.persistence.SavedStores;
import com.dwurdy.straja.support.Fakes;
import com.dwurdy.straja.support.Fakes.*;
import com.dwurdy.straja.support.MemoryStore;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * LAW-002 acceptance coverage: two-stage border post (warn → arrest),
 * single-stage port gate, wrong-way repel, wanted-on-sight, boarding stamps,
 * and the immutable crossing ledger with pre-mutation snapshots.
 */
class CheckpointServiceTest {
    private static final String DIM = "minecraft:overworld";

    private TestServer server;
    private FixedClock clock;
    private StrajaContext ctx;
    private TestDeepScan deepScan;
    private TestWorld world;
    private PrisonService prison;
    private StorageService storage;
    private BoloService bolos;
    private CheckpointService checkpoints;
    private CustodyService custody;
    private PersonnelService personnel;
    private final java.util.Map<String, MemoryStore> personnelRaw = new java.util.HashMap<>();
    private TestPlayer player;

    @BeforeEach
    void setup() {
        server = new TestServer();
        clock = new FixedClock(1_000_000L);
        ctx = Fakes.context(server, clock);
        deepScan = (TestDeepScan) ctx.deepScan();
        world = (TestWorld) ctx.world();
        var players = new PlayerService(ctx);
        var audit = new AuditService(ctx);
        custody = new CustodyService(ctx, players, audit);
        prison = new PrisonService(ctx, players, audit, custody);
        prison.useSeizure(new SeizureService(ctx, audit));
        prison.useBolos(bolos = new BoloService(ctx, players, audit));
        storage = new StorageService(ctx, players, audit, bolos, prison);
        storage.useCustody(custody);
        deepScan.server = server;
        personnel = new PersonnelService(new SavedStores.Personnel(name -> personnelRaw.computeIfAbsent(name, k -> new MemoryStore())), clock, new Fakes.SeqIds());
        checkpoints = new CheckpointService(ctx, audit, prison, storage, bolos, personnel, custody);
        player = server.add("civ");
        player.x = 5; player.y = 60; player.z = -5; // within MAX_STEP of the stage edge
    }

    // ------------------------------------------------------------ helpers

    /** Advances to the next 5-tick scan boundary and runs one scan. */
    private void scan() {
        server.tick = (server.tick / 5 + 1) * 5;
        checkpoints.tick();
    }

    private void move(double x, double y, double z) {
        player.x = x; player.y = y; player.z = z;
        scan();
    }

    /** Builds an unsaved site record — call {@link #save} after configuring. */
    private LawCheckpointRecord site(String id, CheckpointMode mode) {
        var record = new LawCheckpointRecord();
        record.id = id;
        record.name = id;
        record.dimension = DIM;
        record.mode = mode;
        record.pushback = PushbackPoint.at(DIM, 0, 60, -10, 180f);
        return record;
    }

    private void save(LawCheckpointRecord record) {
        var store = ctx.lawCheckpoints().read();
        store.put(record);
        ctx.lawCheckpoints().write(store);
        scan(); // seed prev-position now that a site exists; crossings are detected next scan
    }

    private void globalBan(String itemId) {
        var store = ctx.lawCheckpoints().read();
        store.globalIllegalItems().put(itemId, true);
        ctx.lawCheckpoints().write(store);
    }

    private void carry(String itemId, int count) {
        deepScan.inventories.put(player.uuid,
                List.of(new SnapshotItem("main:0", itemId, count, "", itemId)));
    }

    private List<InspectionLedgerEntry> ledger() {
        return ctx.inspectionLedger().read().entries();
    }

    private InspectionLedgerEntry lastEntry() {
        var entries = ledger();
        return entries.isEmpty() ? null : entries.get(entries.size() - 1);
    }

    private boolean inCell() {
        var rec = ctx.prisonerRegister().read().prisoner(player.uuid.toString());
        return rec != null && rec.status == PrisonerStatus.IN_CELL;
    }

    // ------------------------------------------------------------ AT1: border post

    @Test
    void cleanPlayerPassesStage1() {
        var site = site("border", CheckpointMode.ARREST);
        site.stage1 = LawBounds.of(DIM, 0, 55, 0, 10, 65, 10);
        site.stage2 = LawBounds.of(DIM, 0, 55, 11, 10, 65, 20);
        save(site);

        move(5, 60, 5); // crosses into stage1

        var entry = lastEntry();
        assertNotNull(entry);
        assertEquals(CrossingOutcome.PASS, entry.outcome);
        assertEquals("border", entry.checkpointId);
        assertEquals(player.uuid.toString(), entry.playerUuid);
        assertFalse(inCell());
        assertTrue(player.told("straja.checkpoint.clean"));
    }

    @Test
    void contrabandWarnsAtStage1ThenArrestsAtStage2() {
        var site = site("border", CheckpointMode.ARREST);
        site.stage1 = LawBounds.of(DIM, 0, 55, 0, 10, 65, 10);
        site.stage2 = LawBounds.of(DIM, 0, 55, 11, 10, 65, 20);
        save(site);
        globalBan("minecraft:iron_ingot");
        carry("minecraft:iron_ingot", 3);

        move(5, 60, 5); // stage1 — warn, no custody
        var warn = lastEntry();
        assertNotNull(warn);
        assertEquals(CrossingOutcome.WARN, warn.outcome);
        assertEquals(List.of("3 x minecraft:iron_ingot"), warn.contrabandSummary);
        assertFalse(warn.inventorySnapshot.isEmpty());
        assertFalse(inCell());
        assertTrue(player.told("TITLE:straja.checkpoint.warn_title"));

        move(5, 60, 15); // stage2 — still carrying → arrest
        var arrest = lastEntry();
        assertNotNull(arrest);
        assertEquals(CrossingOutcome.ARREST, arrest.outcome);
        assertEquals("goods not allowed at the border", arrest.detail);
        assertTrue(inCell());
        assertNotNull(prison.activeSentence(player));
        var rec = ctx.prisonerRegister().read().prisoner(player.uuid.toString());
        assertEquals("border", rec.arrestSite);
        assertFalse(rec.arrestSnapshot.isEmpty());
    }

    @Test
    void warnedCarrierWhoEmptiesPassesStage2() {
        var site = site("border", CheckpointMode.ARREST);
        site.stage1 = LawBounds.of(DIM, 0, 55, 0, 10, 65, 10);
        site.stage2 = LawBounds.of(DIM, 0, 55, 11, 10, 65, 20);
        save(site);
        globalBan("minecraft:iron_ingot");
        carry("minecraft:iron_ingot", 3);
        move(5, 60, 5);
        assertEquals(CrossingOutcome.WARN, lastEntry().outcome);

        deepScan.inventories.remove(player.uuid); // dumped the goods
        move(5, 60, 15);
        assertEquals(CrossingOutcome.PASS, lastEntry().outcome);
        assertFalse(inCell());
    }

    @Test
    void bannedPlayerDeniedAtStage1() {
        var site = site("border", CheckpointMode.ARREST);
        site.stage1 = LawBounds.of(DIM, 0, 55, 0, 10, 65, 10);
        site.doors.add(new StoragePoint(DIM, 2, 60, 3));
        site.bannedPlayerUuids.add(player.name);
        save(site);

        move(5, 60, 5);

        var entry = lastEntry();
        assertEquals(CrossingOutcome.DENY, entry.outcome);
        assertFalse(inCell());
        assertEquals(0, player.x, 1e-6);
        assertEquals(-10, player.z, 1e-6); // pushed back to the deny point
        assertEquals("minecraft:overworld,2,60,3", world.closedDoors.get(0));
    }

    // ------------------------------------------------------------ AT3: port gate (single-stage arrest)

    @Test
    void singleStageGateArrestsContrabandImmediately() {
        var site = site("port", CheckpointMode.ARREST);
        site.stage2 = LawBounds.of(DIM, 0, 55, 0, 10, 65, 10); // stage2 only
        save(site);
        globalBan("minecraft:tnt");
        carry("minecraft:tnt", 1);

        move(5, 60, 5);

        var entry = lastEntry();
        assertEquals(CrossingOutcome.ARREST, entry.outcome);
        assertTrue(inCell());
    }

    // ------------------------------------------------------------ AT6: wanted on sight

    @Test
    void thiefArrestedOnSightDespiteCleanInventory() {
        var site = site("border", CheckpointMode.ARREST);
        site.stage2 = LawBounds.of(DIM, 0, 55, 0, 10, 65, 10);
        save(site);
        var store = ctx.storage().read();
        store.markThief(player.uuid.toString(),
                new com.dwurdy.straja.domain.model.ThiefRecord(100, null, clock.nowMillis()));
        ctx.storage().write(store);
        assertTrue(storage.isThief(player.uuid));

        move(5, 60, 5);

        var entry = lastEntry();
        assertEquals(CrossingOutcome.ARREST, entry.outcome);
        assertEquals("wanted by Straja, caught at the border", entry.detail);
        assertTrue(inCell());
        assertFalse(storage.isThief(player.uuid)); // custody consumed the hunt
    }

    @Test
    void fugitiveArrestedRegardlessOfInventory() {
        var site = site("border", CheckpointMode.ARREST);
        site.stage1 = LawBounds.of(DIM, 0, 55, 0, 10, 65, 10);
        save(site);
        var reg = ctx.prisonerRegister().read();
        var rec = new com.dwurdy.straja.domain.model.PrisonerRegisterRecord(
                player.uuid.toString(), player.name, "escaped");
        rec.status = PrisonerStatus.FUGITIVE;
        reg.put(rec);
        ctx.prisonerRegister().write(reg);

        move(5, 60, 5); // stage1 — custody check precedes the warn pipeline

        assertEquals(CrossingOutcome.ARREST, lastEntry().outcome);
        assertTrue(inCell());
    }

    @Test
    void wantedPlayerPushedBackAtDenyGate() {
        var site = site("mine", CheckpointMode.DENY);
        site.stage1 = LawBounds.of(DIM, 0, 55, 0, 10, 65, 10);
        save(site);
        var store = ctx.storage().read();
        store.markThief(player.uuid.toString(),
                new com.dwurdy.straja.domain.model.ThiefRecord(100, null, clock.nowMillis()));
        ctx.storage().write(store);

        move(5, 60, 5);

        var entry = lastEntry();
        assertEquals(CrossingOutcome.DENY, entry.outcome);
        assertEquals("wanted person spotted at the gate", entry.detail);
        assertFalse(inCell());
        assertEquals(-10, player.z, 1e-6); // repelled
    }

    @Test
    void arrestClearsActiveBolos() {
        var site = site("border", CheckpointMode.ARREST);
        site.stage2 = LawBounds.of(DIM, 0, 55, 0, 10, 65, 10);
        save(site);
        var bs = ctx.bolos().read();
        var bolo = new BoloRecord();
        bolo.id = "B1";
        bolo.subjectUuid = player.uuid.toString();
        bolo.subjectName = player.name;
        bolo.status = BoloStatus.ACTIVE;
        bs.records.add(bolo);
        ctx.bolos().write(bs);

        move(5, 60, 5);

        // LAW-007: a lawful arrest resolves the mark — RESOLVED on the books,
        // not CANCELLED (which stays the admin/user cancel outcome).
        assertEquals(BoloStatus.RESOLVED, ctx.bolos().read().records.get(0).status);
        assertTrue(inCell());
    }

    // ------------------------------------------------------------ geometry

    @Test
    void wrongWayLaneCrossingRepelledToOrigin() {
        var site = site("gate", CheckpointMode.DENY);
        // segment x∈[0,10] at z=0; 'from' is the z<0 side — z>0 → z<0 is wrong-way
        site.gates.add(new GateLane(DIM, 0, 0, 10, 0, 5, -5));
        save(site);

        move(5, 60, 2);   // first position, wrong side
        move(5, 60, -2);  // crosses the lane the forbidden way

        var entry = lastEntry();
        assertEquals(CrossingOutcome.DENY, entry.outcome);
        assertEquals("wrong direction at the gate", entry.detail);
        assertEquals(2, player.z, 1e-6); // back at the crossing origin
        assertTrue(player.told("straja.checkpoint.wrongway"));
        assertFalse(inCell());
    }

    @Test
    void rightWayArrivalWithContrabandArrests() {
        var dock = site("dock", CheckpointMode.DENY);
        var gate = site("gate", CheckpointMode.ARREST);
        gate.linkedCheckpointId = "dock";
        gate.gates.add(new GateLane(DIM, 0, 0, 10, 0, 5, -5));
        dock.name = "dock";
        save(dock);
        save(gate);
        globalBan("minecraft:diamond");
        carry("minecraft:diamond", 1);

        move(5, 60, -2);  // right side
        move(5, 60, 2);   // right-way crossing, no stamp → full assessment

        assertEquals(CrossingOutcome.ARREST, lastEntry().outcome);
        assertEquals("banned goods: dodged the boarding check", lastEntry().detail);
        assertTrue(inCell());
    }

    @Test
    void rightWayArrivalCleanPasses() {
        var gate = site("gate", CheckpointMode.ARREST);
        gate.linkedCheckpointId = "dock";
        gate.gates.add(new GateLane(DIM, 0, 0, 10, 0, 5, -5));
        save(gate);

        move(5, 60, -2);
        move(5, 60, 2);

        var entry = lastEntry();
        assertEquals(CrossingOutcome.PASS, entry.outcome);
        assertEquals("clean: passed without boarding", entry.detail);
        assertFalse(inCell());
    }

    @Test
    void teleportJumpIgnored() {
        var site = site("border", CheckpointMode.ARREST);
        site.stage1 = LawBounds.of(DIM, 0, 55, 0, 10, 65, 10);
        save(site);
        globalBan("minecraft:tnt");
        carry("minecraft:tnt", 1);

        move(5, 60, -20); // 15 blocks — step over the guard, position seeds anyway
        move(500, 60, 500); // teleport — not a walking crossing
        move(5, 60, -20); // teleport back outside — lands outside any box, ignored

        assertTrue(ledger().isEmpty());
        assertFalse(inCell());
    }

    @Test
    void teleportIntoArrestZoneIsContained() {
        // Edge-triggered entry treats teleporting into stage2 as an entry —
        // pearl/jump exploits can't bypass the arrest line.
        var site = site("border", CheckpointMode.ARREST);
        site.stage2 = LawBounds.of(DIM, 0, 55, 0, 10, 65, 10);
        save(site);
        globalBan("minecraft:tnt");
        carry("minecraft:tnt", 1);

        move(500, 60, 500); // teleport far away — prev seeds there
        move(5, 60, 5);     // teleport straight into the arrest box

        var entry = lastEntry();
        assertNotNull(entry);
        assertEquals(CrossingOutcome.ARREST, entry.outcome);
        assertTrue(inCell());
    }

    // ------------------------------------------------------------ boarding

    @Test
    void cleanRiderBoardedThenGateConsumesStamp() {
        var dock = site("dock", CheckpointMode.DENY);
        dock.boardZone = new BoardingZone(DIM, 0, -10, 10, 10, 60);
        save(dock);
        var gate = site("gate", CheckpointMode.ARREST);
        gate.linkedCheckpointId = "dock";
        gate.gates.add(new GateLane(DIM, 0, 20, 10, 20, 5, 15));
        save(gate);

        player.ridingBoat = true;
        move(5, 60, 0); // inside the dock zone while riding

        var boarded = lastEntry();
        assertEquals(CrossingOutcome.PASS, boarded.outcome);
        assertEquals("boarded clean", boarded.detail);
        assertTrue(player.told("straja.checkpoint.board_ok"));

        player.ridingBoat = false;
        move(5, 60, 15);  // approach the gate from the 'from' side
        move(5, 60, 25);  // right-way crossing — stamp consumed

        var entry = lastEntry();
        assertEquals(CrossingOutcome.PASS, entry.outcome);
        assertTrue(entry.detail.contains("checked at boarding"));
        assertTrue(player.told("straja.checkpoint.stamp_ok"));
    }

    @Test
    void contrabandRiderArrestedAtBoarding() {
        var dock = site("dock", CheckpointMode.ARREST);
        dock.boardZone = new BoardingZone(DIM, 0, -10, 10, 10, 60);
        save(dock);
        globalBan("minecraft:tnt");
        carry("minecraft:tnt", 2);

        player.ridingBoat = true;
        move(5, 60, 0);

        assertEquals(CrossingOutcome.ARREST, lastEntry().outcome);
        assertTrue(inCell());
    }

    // ------------------------------------------------------------ exemptions & cadence

    @Test
    void exemptAndCreativePlayersSkipped() {
        var site = site("border", CheckpointMode.ARREST);
        site.stage1 = LawBounds.of(DIM, 0, 55, 0, 10, 65, 10);
        save(site);
        globalBan("minecraft:tnt");
        carry("minecraft:tnt", 1);

        // Ops are NOT exempt — the prototype scanned survival ops too.
        player.op = true;
        move(5, 60, 5);
        assertEquals(1, ledger().size());
        assertEquals(CrossingOutcome.WARN, lastEntry().outcome);

        // Site-local exemption (by name) skips evaluation.
        var exempt = server.add("vip");
        var store = ctx.lawCheckpoints().read();
        store.checkpoint("border").exemptions.add(exempt.name);
        ctx.lawCheckpoints().write(store);
        scan();
        exempt.x = 5; exempt.y = 60; exempt.z = -5;
        deepScan.inventories.put(exempt.uuid,
                List.of(new SnapshotItem("main:0", "minecraft:tnt", 1, "", "")));
        scan(); // seeds prev
        exempt.z = 5;
        scan();
        assertEquals(1, ledger().size()); // still only the op's WARN

        // Creative is never policed.
        player.op = false;
        player.gameMode = "creative";
        player.x = 5; player.y = 60; player.z = -5;
        scan();
        move(5, 60, 5);
        assertEquals(1, ledger().size());
    }

    @Test
    void prisonDisabledRepelsInsteadOfPhantomCustody() {
        var site = site("border", CheckpointMode.ARREST);
        site.stage2 = LawBounds.of(DIM, 0, 55, 0, 10, 65, 10);
        save(site);
        globalBan("minecraft:tnt");
        carry("minecraft:tnt", 1);
        ctx.policies().prisonEnabled = false;

        move(5, 60, 5);

        var entry = lastEntry();
        assertEquals(CrossingOutcome.DENY, entry.outcome);
        assertEquals("arrest unavailable: prison switched off", entry.detail);
        assertFalse(inCell()); // no phantom IN_CELL booking
        assertNull(prison.activeSentence(player));
        assertEquals(-10, player.z, 1e-6); // repelled to the deny point
    }

    @Test
    void scanOnlyRunsOnCadence() {
        var site = site("border", CheckpointMode.ARREST);
        site.stage1 = LawBounds.of(DIM, 0, 55, 0, 10, 65, 10);
        save(site);
        globalBan("minecraft:tnt");
        carry("minecraft:tnt", 1);

        server.tick = 1; // not a scan tick
        checkpoints.tick();
        player.x = 5; player.y = 60; player.z = 5;
        server.tick = 2;
        checkpoints.tick();
        assertTrue(ledger().isEmpty());

        scan(); // real scan tick — the staged crossing is now detected
        assertEquals(1, ledger().size());
        assertEquals(CrossingOutcome.WARN, lastEntry().outcome);
    }

    // ------------------------------------------------------------ ledger query

    @Test
    void ledgerCommandShowsNewestFirst() {
        var site = site("border", CheckpointMode.ARREST);
        site.stage1 = LawBounds.of(DIM, 0, 55, 0, 10, 65, 10);
        save(site);
        var viewer = server.add("officer");

        move(5, 60, 5);
        checkpoints.showLedger(viewer, player.name);
        assertTrue(viewer.told("straja.checkpoint.ledger_header"));

        var stranger = server.add("stranger");
        checkpoints.showLedger(stranger, "nobody");
        assertTrue(stranger.told("straja.checkpoint.ledger_empty"));
    }

    // ------------------------------------------------------------ adversarial

    @Test
    void uuidFormBanDeniesAtStage1() {
        var site = site("border", CheckpointMode.ARREST);
        site.stage1 = LawBounds.of(DIM, 0, 55, 0, 10, 65, 10);
        site.bannedPlayerUuids.add(player.uuid.toString());
        save(site);

        move(5, 60, 5);

        var entry = lastEntry();
        assertEquals(CrossingOutcome.DENY, entry.outcome);
        assertEquals("banned", entry.detail);
        assertFalse(inCell());
    }

    @Test
    void uuidFormExemptionSkipsProcessing() {
        var site = site("border", CheckpointMode.ARREST);
        site.stage1 = LawBounds.of(DIM, 0, 55, 0, 10, 65, 10);
        site.exemptions.add(player.uuid.toString());
        save(site);

        move(5, 60, 5);

        assertTrue(ledger().isEmpty());
        assertFalse(inCell());
    }

    @Test
    void nullPersistedCollectionsDoNotBreakScan() {
        var site = site("border", CheckpointMode.ARREST);
        site.stage1 = LawBounds.of(DIM, 0, 55, 0, 10, 65, 10);
        // Gson can persist explicit nulls — the store self-heals them per access.
        site.gates = null;
        site.doors = null;
        site.evidenceChests = null;
        site.bannedPlayerUuids = null;
        site.exemptions = null;
        site.localIllegalItems = null;
        site.localAllowedItems = null;
        site.roleBans = null;
        site.roleCarryBans = null;
        site.legacyBannedNames = null;
        save(site);

        move(5, 60, 5);

        var entry = lastEntry();
        assertNotNull(entry);
        assertEquals(CrossingOutcome.PASS, entry.outcome);
    }

    @Test
    void boardingStampDoesNotClearUnlinkedGate() {
        var dockA = site("dockA", CheckpointMode.DENY);
        dockA.boardZone = new BoardingZone(DIM, 0, -10, 10, 10, 60);
        save(dockA);
        var gate = site("gate", CheckpointMode.ARREST);
        gate.linkedCheckpointId = "dockB"; // stamp was issued by dockA, not dockB
        gate.gates.add(new GateLane(DIM, 0, 20, 10, 20, 5, 15));
        save(gate);

        player.ridingBoat = true;
        move(5, 60, 0); // boarded clean at dockA
        assertEquals("boarded clean", lastEntry().detail);

        player.ridingBoat = false;
        move(5, 60, 15);
        move(5, 60, 25); // right-way crossing — foreign stamp must not be consumed

        var entry = lastEntry();
        assertEquals(CrossingOutcome.PASS, entry.outcome);
        assertEquals("clean: passed without boarding", entry.detail);
        assertFalse(player.told("straja.checkpoint.stamp_ok"));
    }

    @Test
    void laneInAnotherDimensionDoesNotFire() {
        var site = site("gate", CheckpointMode.DENY);
        site.gates.add(new GateLane("minecraft:the_nether", 0, 0, 10, 0, 5, -5));
        save(site);

        move(5, 60, -2);
        move(5, 60, 2); // same coords, but the lane lives in the nether

        assertTrue(ledger().isEmpty());
        assertEquals(2, player.z, 1e-6);
    }

    @Test
    void originExactlyOnLaneIsAmbiguousAndIgnored() {
        var site = site("gate", CheckpointMode.DENY);
        site.gates.add(new GateLane(DIM, 0, 0, 10, 0, 5, -5));
        save(site);

        move(5, 60, 0);  // standing exactly on the lane
        move(5, 60, -2); // departure from on-line — side is indeterminate

        assertTrue(ledger().isEmpty());
        assertEquals(-2, player.z, 1e-6);
    }

    // ------------------------------------------------------------ LAW-003: rules of the gate

    /** AT2 (mine exit, DENY): a MINER carrying camp ore is repelled and told to sell. */
    @Test
    void minerCarryBanRepelsWithQuartermasterRemedy() {
        var mine = site("mine", CheckpointMode.DENY);
        mine.stage1 = LawBounds.of(DIM, 0, 55, 0, 10, 65, 10);
        mine.roleCarryBans.put("MINER", new java.util.ArrayList<>(List.of("minecraft:iron_ore")));
        save(mine);
        personnel.enrollProfessional(player.uuid.toString(), "miner");
        carry("minecraft:iron_ore", 12);

        move(5, 60, 5);

        var entry = lastEntry();
        assertEquals(CrossingOutcome.DENY, entry.outcome);
        assertEquals("role restriction: goods for sale", entry.detail);
        assertTrue(entry.contrabandSummary.stream().anyMatch(l -> l.contains("MINER")));
        assertTrue(player.told("straja.checkpoint.quartermaster"));
        assertEquals(-10, player.z, 1e-6); // pushback point, not through
        assertFalse(inCell());
    }

    /** AT2: the same miner, pockets emptied (sold to the quartermaster), passes. */
    @Test
    void minerAfterSellingPassesCleanly() {
        var mine = site("mine", CheckpointMode.DENY);
        mine.stage1 = LawBounds.of(DIM, 0, 55, 0, 10, 65, 10);
        mine.roleCarryBans.put("MINER", new java.util.ArrayList<>(List.of("minecraft:iron_ore")));
        save(mine);
        personnel.enrollProfessional(player.uuid.toString(), "miner");

        move(5, 60, 5);

        var entry = lastEntry();
        assertEquals(CrossingOutcome.PASS, entry.outcome);
        assertFalse(player.told("straja.checkpoint.quartermaster"));
    }

    /** AT2: a PRISONER is repelled with entirely empty pockets — role bans are absolute. */
    @Test
    void prisonerRoleBanRepelsEvenNaked() {
        var mine = site("mine", CheckpointMode.DENY);
        mine.stage1 = LawBounds.of(DIM, 0, 55, 0, 10, 65, 10);
        mine.roleBans.add("PRISONER");
        save(mine);
        var reg = ctx.prisonerRegister().read();
        var rec = new PrisonerRegisterRecord(player.uuid.toString(), player.name, "camp");
        rec.status = PrisonerStatus.IN_CAMP;
        reg.put(rec);
        ctx.prisonerRegister().write(reg);

        move(5, 60, 5);

        var entry = lastEntry();
        assertEquals(CrossingOutcome.DENY, entry.outcome);
        assertEquals("banned role: PRISONER", entry.detail);
        assertTrue(entry.contrabandSummary.isEmpty()); // clean pockets — repelled anyway
        assertEquals(-10, player.z, 1e-6);
    }

    /** In ARREST mode a carry-ban violation escalates to custody, not pushback. */
    @Test
    void carryBanInArrestModeArrests() {
        var mine = site("mine", CheckpointMode.ARREST);
        mine.stage2 = LawBounds.of(DIM, 0, 55, 0, 10, 65, 10);
        mine.roleCarryBans.put("MINER", new java.util.ArrayList<>(List.of("minecraft:iron_ore")));
        save(mine);
        personnel.enrollProfessional(player.uuid.toString(), "miner");
        carry("minecraft:iron_ore", 3);

        move(5, 60, 5);

        var entry = lastEntry();
        assertEquals(CrossingOutcome.ARREST, entry.outcome);
        assertTrue(inCell());
    }

    /** Role-based exemption: exempt MINER crosses even carrying the restricted item. */
    @Test
    void roleExemptionBypassesInspection() {
        var mine = site("mine", CheckpointMode.DENY);
        mine.stage1 = LawBounds.of(DIM, 0, 55, 0, 10, 65, 10);
        mine.roleCarryBans.put("MINER", new java.util.ArrayList<>(List.of("minecraft:iron_ore")));
        mine.exemptions.add("MINER");
        save(mine);
        personnel.enrollProfessional(player.uuid.toString(), "miner");
        carry("minecraft:iron_ore", 5);

        move(5, 60, 5);

        assertTrue(ledger().isEmpty()); // fully bypassed — no PASS row, no repel
        assertEquals(5, player.z, 1e-6);
    }

    /** Policy stacking: global + local + carry-ban all resolve in one inspection. */
    @Test
    void policyStacksGlobalLocalAndCarryBan() {
        var site = site("border", CheckpointMode.ARREST);
        site.stage1 = LawBounds.of(DIM, 0, 55, 0, 10, 65, 10);
        site.localIllegalItems.add("minecraft:tnt");
        site.roleCarryBans.put("MINER", new java.util.ArrayList<>(List.of("minecraft:iron_ore")));
        save(site);
        globalBan("minecraft:diamond");
        personnel.enrollProfessional(player.uuid.toString(), "miner");
        deepScan.inventories.put(player.uuid, List.of(
                new SnapshotItem("main:0", "minecraft:diamond", 1, "", "minecraft:diamond"),
                new SnapshotItem("main:1", "minecraft:tnt", 4, "", "minecraft:tnt"),
                new SnapshotItem("main:2", "minecraft:iron_ore", 7, "", "minecraft:iron_ore")));

        move(5, 60, 5);

        var entry = lastEntry();
        assertEquals(CrossingOutcome.WARN, entry.outcome);
        assertTrue(entry.contrabandSummary.stream().anyMatch(l -> l.contains("minecraft:diamond")));
        assertTrue(entry.contrabandSummary.stream().anyMatch(l -> l.contains("minecraft:tnt")));
        assertTrue(entry.contrabandSummary.stream().anyMatch(l -> l.contains("minecraft:iron_ore") && l.contains("MINER")));
        assertTrue(player.told("straja.checkpoint.quartermaster"));
    }

    @Test
    void removalClearsBareDeepScanKeysOnlyForTheDefaultNamespace() {
        var admin = server.add("admin");
        var gate = site("gate", CheckpointMode.ARREST);
        gate.stage1 = LawBounds.of(DIM, 0, 55, 0, 10, 65, 10);
        save(gate);
        personnel.enrollProfessional(player.uuid.toString(), "miner");
        for (String item : List.of("dirt", "minecraft:dirt", "other:dirt")) {
            checkpoints.setIllegalItem(admin, item, null, true);
            checkpoints.setIllegalItem(admin, item, "gate", true);
            checkpoints.setCarryBan(admin, "gate", "miner", item, true);
        }
        deepScan.inventories.put(player.uuid, List.of(new SnapshotItem("main:0>deep", "dirt", 1, "", "dirt")));
        move(5, 60, 5);
        assertEquals(CrossingOutcome.WARN, lastEntry().outcome);
        assertTrue(lastEntry().contrabandSummary.stream().anyMatch(line -> line.contains("MINER")));

        checkpoints.setIllegalItem(admin, "minecraft:dirt", null, false);
        checkpoints.setIllegalItem(admin, "minecraft:dirt", "gate", false);
        checkpoints.setCarryBan(admin, "gate", "miner", "minecraft:dirt", false);
        var store = ctx.lawCheckpoints().read();
        assertFalse(store.globalIllegalItems().containsKey("dirt"));
        assertFalse(store.globalIllegalItems().containsKey("minecraft:dirt"));
        assertTrue(store.globalIllegalItems().containsKey("other:dirt"));
        assertEquals(List.of("other:dirt"), store.checkpoint("gate").localIllegalItems);
        assertEquals(List.of("other:dirt"), store.checkpoint("gate").roleCarryBans.get("MINER"));
    }

    /** Admin policy commands mutate the store and propagate to linked gates. */
    @Test
    void adminPolicyCommandsApplyAndPropagateToLinkedSites() {
        var admin = server.add("admin");
        var entry = site("entry", CheckpointMode.ARREST);
        var exit = site("exit", CheckpointMode.ARREST);
        entry.linkedCheckpointId = "exit";
        save(entry);
        save(exit);

        checkpoints.setIllegalItem(admin, "minecraft:tnt", "entry", true);
        checkpoints.setRoleBan(admin, "entry", "prisoner", true);
        checkpoints.setCarryBan(admin, "entry", "miner", "minecraft:iron_ore", true);
        checkpoints.setExemption(admin, "entry", "FERRYMAN", true);
        checkpoints.setExemption(admin, "global", "vip", true);
        checkpoints.setIllegalItem(admin, "minecraft:bedrock", null, true);

        var store = ctx.lawCheckpoints().read();
        var e = store.checkpoint("entry");
        var x = store.checkpoint("exit");
        assertTrue(e.localIllegalItems.contains("minecraft:tnt"));
        assertTrue(x.localIllegalItems.contains("minecraft:tnt"));     // linked propagation
        assertTrue(e.roleBans.contains("PRISONER"));
        assertTrue(x.roleBans.contains("PRISONER"));
        assertTrue(e.roleCarryBans.get("MINER").contains("minecraft:iron_ore"));
        assertTrue(x.roleCarryBans.get("MINER").contains("minecraft:iron_ore"));
        assertTrue(e.exemptions.contains("FERRYMAN"));
        assertTrue(x.exemptions.contains("FERRYMAN"));
        assertTrue(store.globalExemptions().contains("vip"));
        assertTrue(Boolean.TRUE.equals(store.globalIllegalItems().get("minecraft:bedrock")));
        assertTrue(admin.told("straja.checkpoint.policy_set"));

        checkpoints.setRoleBan(admin, "entry", "prisoner", false);
        store = ctx.lawCheckpoints().read();
        assertTrue(store.checkpoint("entry").roleBans.isEmpty());
        assertTrue(store.checkpoint("exit").roleBans.isEmpty());

        checkpoints.setIllegalItem(admin, "minecraft:tnt", "nowhere", true);
        assertTrue(admin.told("straja.checkpoint.no_site"));
    }
}
