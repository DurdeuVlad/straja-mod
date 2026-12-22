package com.dwurdy.straja.application.service;

import com.dwurdy.straja.adapter.out.persistence.SavedStores;
import com.dwurdy.straja.adapter.out.persistence.StoreAccess;
import com.dwurdy.straja.application.StrajaContext;
import com.dwurdy.straja.domain.model.Settlement;
import com.dwurdy.straja.support.Fakes;
import com.dwurdy.straja.support.Fakes.FixedClock;
import com.dwurdy.straja.support.Fakes.TestCurrency;
import com.dwurdy.straja.support.Fakes.TestPlayer;
import com.dwurdy.straja.support.Fakes.TestServer;
import com.dwurdy.straja.support.MemoryStore;
import java.util.HashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** #263: wages set in game, and a payday that never pays twice or loses pay. */
class PayrollServiceTest {
    private static final int BRASS = 64;

    private final HashMap<String, MemoryStore> memory = new HashMap<>();
    private final StoreAccess access = name -> memory.computeIfAbsent(name, k -> new MemoryStore());
    private TestServer server;
    private FixedClock clock;
    private StrajaContext ctx;
    private PlayerService players;
    private GuardService guards;
    private SettlementService settlements;
    private PayrollService payroll;
    private TestCurrency currency;
    private TestPlayer admin;
    private TestPlayer builder;

    @BeforeEach
    void setup() {
        server = new TestServer();
        clock = new FixedClock(1_000_000L);
        ctx = Fakes.context(server, clock);
        currency = (TestCurrency) ctx.currency();
        wire();
        admin = server.add("admin");
        builder = server.add("builder");
    }

    /** Builds the services over the saved data, as a server start does. */
    private void wire() {
        var audit = new AuditService(ctx);
        players = new PlayerService(ctx);
        guards = new GuardService(ctx, players, audit, new EquipmentService(ctx));
        settlements = new SettlementService(new SavedStores.Settlements(access), clock, ctx.ids(), ctx.currency());
        guards.useV2Settlements(settlements);
        payroll = new PayrollService(ctx, new SavedStores.Payroll(access), players, guards, settlements,
                new LetterService(new SavedStores.Letters(access), server, clock, audit), audit);
    }

    private void hire(int brassPerHour) {
        assertTrue(payroll.addRank(admin, "Mason", brassPerHour));
        assertTrue(payroll.addMember(admin, builder.uuid, builder.name, "mason"));
    }

    private void work(int minutes, boolean moving) {
        for (int i = 0; i < minutes * 2; i++) {
            if (moving) builder.x += 1;
            clock.advance(30_000);
            for (int t = 0; t < 600; t++) payroll.tick();
        }
    }

    private void earn(TestPlayer guard, int amount) {
        var state = players.state(guard.uuid);
        state.unpaidSalary += amount;
        players.save(guard.uuid, state);
    }

    @Test
    void hiredBuilderIsPaidForActiveTimeExactlyOnce() {
        hire(10);
        work(60, true);
        assertEquals(1, payroll.payday(admin));
        assertEquals(10 * BRASS, currency.balance);
        assertEquals(0, payroll.payday(admin));
        assertEquals(10 * BRASS, currency.balance);
    }

    @Test
    void standingStillStopsThePay() {
        hire(60);
        work(120, false);
        payroll.payday(admin);
        assertTrue(currency.balance <= 60 * BRASS * (ctx.policies().salaryActivityGraceSeconds + 60) / 3600,
                "paid " + currency.balance);
    }

    @Test
    void timeShortOfACoinCarriesOver() {
        payroll.addRank(admin, "slow", 1); // 64 bronze per hour: one per 56.25 seconds
        payroll.addMember(admin, builder.uuid, builder.name, "slow");
        for (int i = 0; i < 120; i++) {
            builder.x += 1;
            clock.advance(30_000);
            for (int t = 0; t < 600; t++) payroll.tick();
            payroll.payday(admin);
        }
        assertTrue(currency.balance <= BRASS && currency.balance >= BRASS - 13, "paid " + currency.balance);
        assertTrue(currency.balance > 30);
    }

    @Test
    void offlineMemberIsPaidOnReturnAfterARestart() {
        hire(10);
        work(60, true);
        builder.online = false;
        assertEquals(1, payroll.payday(admin));
        assertEquals(0, currency.balance);
        wire();
        assertEquals(0, payroll.payday(admin));
        builder.online = true;
        guards.salary(builder);
        assertEquals(10 * BRASS, currency.balance);
        guards.salary(builder);
        assertEquals(10 * BRASS, currency.balance);
    }

    @Test
    void guardsAreNotPaidTwiceForTheSameTime() {
        var state = players.state(builder.uuid);
        state.rank = 1;
        players.save(builder.uuid, state);
        hire(10);
        work(60, true);
        assertEquals(0, payroll.payday(admin), "a guard earns on duty, not for being online");
        earn(builder, 100);
        assertEquals(1, payroll.payday(admin));
        assertEquals(100, currency.balance);
        assertEquals(0, players.state(builder.uuid).unpaidSalary);
    }

    @Test
    void sameSalaryEarnedTwiceInOneDayIsPaidTwice() {
        earn(builder, 100);
        guards.salary(builder);
        earn(builder, 100);
        guards.salary(builder);
        assertEquals(200, currency.balance);
    }

    @Test
    void salaryThatWaitedIsNotPaidAgainFromTheBalance() {
        earn(builder, 100);
        builder.online = false;
        guards.salary(builder);
        builder.online = true;
        for (Settlement due : settlements.pendingFor(builder.uuid.toString())) settlements.payout(due, builder);
        guards.salary(builder);
        assertEquals(100, currency.balance);
    }

    @Test
    void oldPendingSettlementIsReplacedNotAdded() {
        var old = settlements.create(builder.uuid.toString(), Settlement.SettlementCategory.LEGACY_SALARY,
                100, "LEGACY_SALARY:old", "1");
        var state = players.state(builder.uuid);
        state.unpaidSalary = 130;
        state.salaryPaymentStatus = "PENDING";
        state.salaryPayoutId = old.settlementId;
        players.save(builder.uuid, state);
        guards.salary(builder);
        assertEquals(130, currency.balance);
    }

    @Test
    void oldPendingSettlementAlreadyPaidIsTakenOff() {
        var old = settlements.create(builder.uuid.toString(), Settlement.SettlementCategory.LEGACY_SALARY,
                100, "LEGACY_SALARY:old", "1");
        settlements.payout(old, builder);
        var state = players.state(builder.uuid);
        state.unpaidSalary = 130;
        state.salaryPaymentStatus = "PENDING";
        state.salaryPayoutId = old.settlementId;
        players.save(builder.uuid, state);
        guards.salary(builder);
        assertEquals(130, currency.balance);
    }

    @Test
    void payIsInBrassAndRepeatable() {
        assertTrue(payroll.pay(admin, builder.uuid, builder.name, 5));
        assertTrue(payroll.pay(admin, builder.uuid, builder.name, 5));
        assertEquals(10 * BRASS, currency.balance);
        assertFalse(payroll.pay(admin, builder.uuid, builder.name, Integer.MAX_VALUE));
    }

    @Test
    void aFullInventoryNeitherGrowsTheRecordNorLosesPay() {
        currency.room = 0;
        for (int i = 0; i < 50; i++) assertTrue(payroll.pay(admin, builder.uuid, builder.name, 1));
        assertEquals(50, currency.depositCalls, "one payment tries one payout, not every waiting one");
        for (Settlement waiting : settlements.all()) {
            assertTrue(waiting.payoutAttempts.size() <= 1, "failed attempts replace each other");
        }
        assertEquals(0, currency.balance);

        currency.room = Integer.MAX_VALUE;
        guards.salary(builder);
        assertEquals(50 * BRASS, currency.balance);
        guards.salary(builder);
        assertEquals(50 * BRASS, currency.balance);
    }

    @Test
    void aPayoutThatFitsIsNotHeldUpByALargerOne() {
        currency.room = 10 * BRASS;
        assertTrue(payroll.pay(admin, builder.uuid, builder.name, 500));
        assertTrue(payroll.pay(admin, builder.uuid, builder.name, 5));
        assertEquals(5 * BRASS, currency.balance);
    }

    @Test
    void oldPaidRecordsAreDroppedAndUnpaidOnesStay() {
        assertTrue(payroll.pay(admin, builder.uuid, builder.name, 1));
        currency.room = 0;
        assertTrue(payroll.pay(admin, builder.uuid, builder.name, 2));
        clock.advance(SettlementService.SETTLED_RETENTION_MS + 1);
        assertTrue(payroll.pay(admin, builder.uuid, builder.name, 3));
        assertEquals(java.util.List.of(2L * BRASS, 3L * BRASS),
                settlements.all().stream().map(s -> s.amount).toList());
        assertEquals(2, new SavedStores.Settlements(access).read().settlementKeyIndex.size());
    }

    @Test
    void ranksAndMembersSurviveARestart() {
        hire(10);
        wire();
        assertEquals(java.util.Set.of("mason"), payroll.rankNames());
        assertFalse(payroll.deleteRank(admin, "mason"), "a rank in use stays");
        assertTrue(payroll.removeMember(admin, "BUILDER"));
        assertTrue(payroll.deleteRank(admin, "mason"));
        assertFalse(payroll.addMember(admin, builder.uuid, builder.name, "mason"));
    }

    @Test
    void newRankDoesNotRepriceTimeAlreadyWorked() {
        hire(10);
        work(60, true);
        payroll.addRank(admin, "chief", 100);
        payroll.addMember(admin, builder.uuid, builder.name, "chief");
        payroll.payday(admin);
        assertEquals(10 * BRASS, currency.balance
                + settlements.pendingFor(builder.uuid.toString()).stream().mapToLong(s -> s.amount).sum());
    }
}
