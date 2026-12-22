package com.dwurdy.straja.application.service;

import com.dwurdy.straja.application.StrajaContext;
import com.dwurdy.straja.application.port.out.ItemView;
import com.dwurdy.straja.domain.model.ItemSpec;
import com.dwurdy.straja.domain.model.Mission;
import com.dwurdy.straja.domain.model.MissionObjective;
import com.dwurdy.straja.domain.model.Rank;
import com.dwurdy.straja.support.Fakes;
import com.dwurdy.straja.support.Fakes.FixedClock;
import com.dwurdy.straja.support.Fakes.TestContainers;
import com.dwurdy.straja.support.Fakes.TestCurrency;
import com.dwurdy.straja.support.Fakes.TestPlayer;
import com.dwurdy.straja.support.Fakes.TestServer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** #261 counted goals, #262 mission boards and deposit chests. */
class MissionBoardServiceTest {
    private static final String WORLD = "minecraft:overworld";
    private static final String ZOMBIE = "minecraft:zombie";

    private TestServer server;
    private FixedClock clock;
    private StrajaContext ctx;
    private PlayerService players;
    private MissionService missions;
    private MissionBoardService board;
    private TestContainers chests;
    private TestCurrency currency;
    private TestPlayer officer;
    private TestPlayer guard;
    private TestPlayer other;
    private final List<String> supplied = new ArrayList<>();

    @BeforeEach
    void setup() {
        server = new TestServer();
        clock = new FixedClock(1_000_000L);
        ctx = Fakes.context(server, clock);
        chests = (TestContainers) ctx.containers();
        currency = (TestCurrency) ctx.currency();
        wire();
        officer = guard("officer", Rank.CAPITAN);
        guard = guard("guard", Rank.GUARD);
        other = guard("other", Rank.GUARD);
        chests.placeContainer(WORLD, 0, 0, 0);
        chests.placeContainer(WORLD, 5, 0, 0);
        board.togglePick(officer, MissionBoardService.BOARD);
        assertTrue(board.onClick(officer, WORLD, 0, 0, 0));
        board.togglePick(officer, MissionBoardService.DEPOSIT);
        assertTrue(board.onClick(officer, WORLD, 5, 0, 0));
    }

    /** Fresh services over the same saved data, as after a restart. */
    private void wire() {
        players = new PlayerService(ctx);
        missions = new MissionService(ctx, players, new AuditService(ctx));
        missions.useSupply((item, count) -> supplied.add(item + "x" + count));
        board = new MissionBoardService(ctx, players, missions);
    }

    private TestPlayer guard(String name, Rank rank) {
        TestPlayer player = server.add(name);
        var state = players.state(player.uuid());
        state.rank = rank.level();
        players.save(player.uuid(), state);
        return player;
    }

    private void post(String objective, int reward) {
        if (officer.mainHand().isEmpty()) {
            officer.give(ItemSpec.of(MissionService.ORDER_BOOK, 1));
            officer.selectSlot(0);
        }
        missions.draftWrite(officer, 60, "acum", reward, 0, objective);
        missions.draftScope(officer, "junior", 1, false);
        missions.draftSign(officer);
        missions.draftPackage(officer);
        assertTrue(board.onClick(officer, WORLD, 0, 0, 0));
    }

    private String postingId() {
        return ctx.missions().read().postings.get(0).id;
    }

    private Mission latest() {
        var all = ctx.missions().read().missions;
        return all.get(all.size() - 1);
    }

    private void deposit(TestPlayer player, String item, int count) {
        chests.put(WORLD, 5, 0, 0, item, count);
        assertFalse(board.onClick(player, WORLD, 5, 0, 0), "a deposit chest still opens");
        board.onContainerClosed(player);
    }

    private int inDeposit(String item) {
        return chests.countUnits(WORLD, 5, 0, 0, Map.of(item, 1));
    }

    // ------------------------------------------------------------ goal tags

    private static MissionObjective.Parsed parse(String text) {
        return MissionObjective.parse(text, id -> id.equals("minecraft:bread"), id -> id.equals(ZOMBIE));
    }

    @Test
    void tagsAreReadAndPlainTextIsLeftAlone() {
        var kill = parse("[kill zombie 10] Clear the mine");
        assertEquals(new MissionObjective(MissionObjective.Type.KILL_MOB, ZOMBIE, 10), kill.goal());
        assertTrue(kill.text().endsWith("Clear the mine"));
        assertEquals("Bandit Chief", parse("[monstru Bandit Chief 1]").goal().target());
        assertEquals("minecraft:bread", parse("[fetch bread 32]").goal().target());
        assertNull(parse("Guard the gate").goal());
        assertNull(parse("[urgent matter] Guard the gate").goal());
        assertNull(parse("[urgent matter] Guard the gate").error());
        assertNotNull(parse("[fetch bred 32]").error());
        assertNotNull(parse("[kill create:nothing 3]").error());
        assertNotNull(parse("[kill zombie 0]").error());
        assertNotNull(parse("[kill zombie 999999999]").error());
    }

    // ------------------------------------------------------------ board

    @Test
    void killOrderPaysTheKillerWhenDoneAndOnlyOnce() {
        post("[kill zombie 3] Curăță mina", 20);
        assertTrue(board.take(guard, postingId()));
        missions.onKill(other, ZOMBIE, "Zombie", false);
        missions.onKill(guard, "minecraft:cow", "Cow", false);
        missions.onKill(guard, ZOMBIE, "Zombie", false);
        missions.onKill(guard, ZOMBIE, "Zombie", false);
        assertEquals("ACCEPTED", latest().status);
        wire();
        missions.onKill(guard, ZOMBIE, "Zombie", false);
        assertEquals("COMPLETED", latest().status);
        assertEquals(20, currency.balance);
        missions.onKill(guard, ZOMBIE, "Zombie", false);
        assertEquals(20, currency.balance);
        assertEquals(3, latest().goalProgress.values().stream().mapToInt(i -> i).sum());
    }

    @Test
    void eachCopyGoesToADifferentGuard() {
        post("[kill zombie 1]", 10);
        String id = postingId();
        int copies = ctx.missions().read().postings.get(0).copiesLeft;
        assertTrue(board.take(guard, id));
        assertFalse(board.take(guard, id));
        assertFalse(board.take(officer, id), "the issuer cannot pay themself");
        assertTrue(board.take(other, id));
        assertEquals(copies - 2, ctx.missions().read().postings.get(0).copiesLeft);
    }

    @Test
    void outsidersAndDistantPlayersCannotTakeOrders() {
        post("[kill zombie 1]", 10);
        TestPlayer outsider = server.add("outsider");
        assertFalse(board.take(outsider, postingId()));
        guard.x = 100;
        assertFalse(board.take(guard, postingId()));
        guard.x = 0;
        assertTrue(board.take(guard, postingId()));
    }

    @Test
    void activeLimitCountsBoardMissions() {
        for (int i = 0; i <= ctx.policies().missionMaxActivePerPlayer; i++) {
            post("[kill zombie 5]", 1);
            var postings = ctx.missions().read().postings;
            boolean taken = board.take(guard, postings.get(postings.size() - 1).id);
            assertEquals(i < ctx.policies().missionMaxActivePerPlayer, taken);
        }
    }

    @Test
    void takingDownAnOrderFreesItsBudget() {
        post("[kill zombie 1]", 100);
        assertTrue(ctx.missions().read().rewardBudgets.values().stream().mapToInt(i -> i).sum() > 0);
        assertFalse(board.remove(guard, postingId()));
        assertTrue(board.remove(officer, postingId()));
        assertEquals(0, ctx.missions().read().rewardBudgets.values().stream().mapToInt(i -> i).sum());
        assertTrue(ctx.missions().read().postings.isEmpty());
    }

    @Test
    void forgottenOrdersExpireAndFreeTheirBudget() {
        post("[kill zombie 1]", 100);
        clock.advance(8L * 24 * 60 * 60 * 1000);
        missions.tick();
        assertTrue(ctx.missions().read().postings.isEmpty());
    }

    @Test
    void plainOrderFromTheBoardStillNeedsAReport() {
        post("Păzește poarta", 10);
        assertTrue(board.take(guard, postingId()));
        assertFalse(board.turnIn(guard, latest().id));
        assertTrue(missions.report(guard, latest().id, "gata"));
        assertEquals("REPORTED", latest().status);
        assertEquals(0, currency.balance);
        assertTrue(missions.complete(officer, latest().id));
        assertEquals(10, currency.balance);
    }

    // ------------------------------------------------------------ deposits

    @Test
    void depositTakesOnlyWhatTheMissionNeeds() {
        post("[fetch bread 32] Provizii", 15);
        board.take(guard, postingId());
        deposit(guard, "minecraft:bread", 20);
        assertEquals(0, inDeposit("minecraft:bread"));
        assertEquals("ACCEPTED", latest().status);
        chests.put(WORLD, 5, 0, 0, "minecraft:dirt", 7);
        deposit(guard, "minecraft:bread", 20);
        assertEquals("COMPLETED", latest().status);
        assertEquals(8, inDeposit("minecraft:bread"));
        assertEquals(7, inDeposit("minecraft:dirt"));
        assertEquals(15, currency.balance);
        assertEquals(List.of("minecraft:breadx20", "minecraft:breadx12"), supplied);
    }

    @Test
    void depositByAGuardWithoutTheMissionStaysInTheChest() {
        post("[fetch bread 32]", 15);
        board.take(guard, postingId());
        deposit(other, "minecraft:bread", 20);
        assertEquals(20, inDeposit("minecraft:bread"));
    }

    @Test
    void turningInTakesCarriedItemsOnlyWhenThereAreEnough() {
        post("[fetch bread 32]", 15);
        board.take(guard, postingId());
        guard.inventory.slots.set(0, new ItemView("minecraft:bread", 31, 64, Map.of()));
        assertFalse(board.turnIn(guard, latest().id));
        assertEquals(31, guard.inventory.slots.get(0).count());
        guard.inventory.slots.set(1, new ItemView("minecraft:bread", 5, 64, Map.of("a", "b")));
        assertTrue(board.turnIn(guard, latest().id));
        assertEquals(4, guard.inventory.slots.get(1).count());
        assertEquals(15, currency.balance);
    }

    // ------------------------------------------------------------ officer missions

    @Test
    void officerStillClosesACountedMissionTheyHandedOut() {
        missions.createMission(officer, guard, 30, "[player rival 2] Duel", 20);
        missions.accept(guard, latest().id);
        assertFalse(missions.report(guard, latest().id, "gata"));
        missions.onKill(guard, "minecraft:player", "Rival", true);
        missions.onKill(guard, ZOMBIE, "rival", false);
        missions.onKill(guard, "minecraft:player", "rival", true);
        assertEquals("ACCEPTED", latest().status);
        assertTrue(missions.report(guard, latest().id, null));
        assertEquals("REPORTED", latest().status);
        assertEquals(0, currency.balance);
    }

    // ------------------------------------------------------------ setup

    @Test
    void boardsSurviveARestartAndCanBeRemoved() {
        wire();
        assertTrue(board.onClick(guard, WORLD, 0, 0, 0));
        assertFalse(board.onClick(guard, WORLD, 9, 0, 0));
        board.togglePick(officer, MissionBoardService.BOARD);
        assertTrue(board.onClick(officer, WORLD, 0, 0, 0));
        assertFalse(board.onClick(guard, WORLD, 0, 0, 0));
    }

    @Test
    void logoutDisarmsThePicker() {
        board.togglePick(officer, MissionBoardService.BOARD);
        board.onLogout(officer.uuid());
        assertFalse(board.onClick(officer, WORLD, 9, 0, 0));
    }
}
