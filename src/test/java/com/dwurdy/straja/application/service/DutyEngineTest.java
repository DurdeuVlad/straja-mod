package com.dwurdy.straja.application.service;

import static org.junit.jupiter.api.Assertions.*;

import com.dwurdy.straja.domain.model.DutyEngine;
import com.dwurdy.straja.domain.model.StrajaPolicies;
import com.dwurdy.straja.domain.model.GuardState;
import com.dwurdy.straja.domain.model.Rank;
import com.dwurdy.straja.domain.model.Result;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

class DutyEngineTest {
    private static final StrajaPolicies POLICY = new StrajaPolicies();
    private static final List<String> ROUTE = List.of("checkpoint_1", "checkpoint_2", "checkpoint_3", "checkpoint_4");

    private GuardState juniorOnDuty() {
        GuardState state = new GuardState();
        state.rank = Rank.STAGIAR.level();
        state.invited = true;
        state.quizPassed = true;
        Result result = DutyEngine.startDuty(state, ROUTE, 0, Map.of(), POLICY);
        assertTrue(result.ok(), "startDuty refused: " + result.code());
        return state;
    }

    // ---------------------------------------------------------------- start

    @Test
    void startDutyRequiresRankAndCleanStatus() {
        GuardState state = new GuardState();
        assertEquals("rank_required", DutyEngine.startDuty(state, ROUTE, 0, Map.of(), POLICY).code());

        state.rank = Rank.STAGIAR.level();
        state.suspended = true;
        assertEquals("suspended", DutyEngine.startDuty(state, ROUTE, 0, Map.of(), POLICY).code());

        state.suspended = false;
        state.resignationPending = true;
        assertEquals("resignation_pending", DutyEngine.startDuty(state, ROUTE, 0, Map.of(), POLICY).code());
    }

    @Test
    void startDutyRejectsDuplicateOrEmptyRoutes() {
        GuardState state = new GuardState();
        state.rank = Rank.STAGIAR.level();
        assertEquals("route_invalid", DutyEngine.startDuty(state,
                List.of("a", "a", "b", "c"), 0, Map.of(), POLICY).code());
        assertEquals("route_invalid", DutyEngine.startDuty(state, List.of(), 0, Map.of(), POLICY).code());
        assertEquals("route_invalid", DutyEngine.startDuty(state, null, 0, Map.of(), POLICY).code());
        // variable-length routes are legal at engine level — the minimum is a
        // service/policy concern enforced before the engine runs
        GuardState two = new GuardState();
        two.rank = Rank.STAGIAR.level();
        assertTrue(DutyEngine.startDuty(two, List.of("a", "b"), 0, Map.of(), POLICY).ok());
        GuardState six = new GuardState();
        six.rank = Rank.STAGIAR.level();
        assertTrue(DutyEngine.startDuty(six,
                List.of("a", "b", "c", "d", "e", "f"), 0, Map.of(), POLICY).ok());
    }

    @Test
    void startDutySetsDeadlineFromMissionMinutes() {
        GuardState state = new GuardState();
        state.rank = Rank.STAGIAR.level();
        var result = DutyEngine.startDuty(state, ROUTE, 1_000, Map.of("checkpoint_1", 45), POLICY);
        assertTrue(result.ok());
        assertEquals(1_000 + 45 * DutyEngine.MINUTE_MS, state.deadlineAt);
        assertEquals("ACTIVE", state.patrolState);
        assertEquals(0, state.patrolIndex);
    }

    @Test
    void configuredTimersOverrideDefaults() {
        StrajaPolicies custom = new StrajaPolicies();
        custom.checkpointUnlockMinutes = 20;
        custom.checkpointDeadlineMinutes = 60;
        custom.serviceBlockMinutes = 5;
        custom.dutyRouteMode = "ROUTE";
        GuardState state = new GuardState();
        state.rank = Rank.STAGIAR.level();
        var result = DutyEngine.startDuty(state, ROUTE, 0, Map.of(), custom);
        assertTrue(result.ok());
        assertEquals(60 * DutyEngine.MINUTE_MS, state.deadlineAt);

        Result first = DutyEngine.activateCheckpoint(state, "checkpoint_1", 60_000, 20, Map.of(), custom);
        assertTrue(first.ok());
        assertEquals(60_000 + 20 * DutyEngine.MINUTE_MS, state.waitingUntil);
    }

    @Test
    void configuredServiceBlockMinutesChangeAccrual() {
        StrajaPolicies custom = new StrajaPolicies();
        custom.serviceBlockMinutes = 5;
        GuardState state = juniorOnDuty();
        // 12 minutes -> 2 service points (would be 1 under the default 10)
        DutyEngine.accrue(state, 12 * DutyEngine.MINUTE_MS, 20, custom);
        assertEquals(2, state.serviceBlocks);
    }

    // ---------------------------------------------------------------- checkpoints

    @Test
    void firstRoundOfAFreeBeatShiftHasNoPauses() {
        GuardState state = juniorOnDuty();
        for (int i = 0; i < 3; i++) {
            var reached = DutyEngine.activateCheckpoint(state, ROUTE.get(i), 60_000 + i, 20, Map.of(), POLICY);
            assertTrue(reached.ok());
            assertEquals("ACTIVE", state.patrolState);
            assertEquals(i + 1, state.patrolIndex);
            assertNull(state.waitingUntil);
            assertEquals(60_000 + i + 30 * DutyEngine.MINUTE_MS, state.deadlineAt);
            assertTrue(reached.events().stream().anyMatch(e -> e.type().equals("checkpoint_next")));
        }
        DutyEngine.activateCheckpoint(state, "checkpoint_4", 70_000, 20, Map.of(), POLICY);
        assertEquals("WAITING", state.patrolState, "a finished round is followed by a pause");

        // From the second round on, every checkpoint is followed by the pause.
        DutyEngine.tickDuty(state, 700_000, 20, Map.of(), POLICY, null);
        DutyEngine.activateCheckpoint(state, "checkpoint_1", 710_000, 20, Map.of(), POLICY);
        assertEquals("WAITING", state.patrolState);
        assertEquals(710_000 + DutyEngine.DEFAULT_UNLOCK_MINUTES * DutyEngine.MINUTE_MS, state.waitingUntil);
    }

    @Test
    void checkpointFlowWaitsThenActivatesNext() {
        GuardState state = juniorOnDuty();
        state.patrolRounds = 1;
        // Wrong checkpoint rejected.
        Result wrong = DutyEngine.activateCheckpoint(state, "checkpoint_2", 60_000, 20, Map.of(), POLICY);
        assertEquals("wrong_checkpoint", wrong.code());

        // First checkpoint at t=60s -> WAITING until t=60s+10min.
        Result first = DutyEngine.activateCheckpoint(state, "checkpoint_1", 60_000, 20, Map.of(), POLICY);
        assertTrue(first.ok());
        assertEquals("WAITING", state.patrolState);
        assertEquals(60_000 + DutyEngine.DEFAULT_UNLOCK_MINUTES * DutyEngine.MINUTE_MS, state.waitingUntil);
        assertNull(state.deadlineAt);

        // During the wait, ticking is inert for the patrol.
        var duringWait = DutyEngine.tickDuty(state, 300_000, 20, Map.of(), POLICY, null);
        assertEquals("WAITING", state.patrolState);

        // Wait expires -> next checkpoint ACTIVE with a fresh deadline.
        var after = DutyEngine.tickDuty(state, 700_000, 20, Map.of(), POLICY, null);
        assertEquals("ACTIVE", state.patrolState);
        assertEquals(700_000 + 30 * DutyEngine.MINUTE_MS, state.deadlineAt);
    }

    @Test
    void finalCheckpointCompletesPatrolByDefault() {
        StrajaPolicies route = new StrajaPolicies();
        route.dutyRouteMode = "ROUTE"; // patrolRounds is a route-mode knob
        GuardState state = new GuardState();
        state.rank = Rank.STAGIAR.level();
        state.invited = true;
        state.quizPassed = true;
        assertTrue(DutyEngine.startDuty(state, ROUTE, 0, Map.of(), route).ok());
        for (int i = 0; i < 3; i++) {
            DutyEngine.activateCheckpoint(state, ROUTE.get(i), 60_000, 20, Map.of(), route);
            DutyEngine.tickDuty(state, 60_000 + DutyEngine.DEFAULT_UNLOCK_MINUTES * DutyEngine.MINUTE_MS + 1, 20, Map.of(), route, null);
        }
        Result last = DutyEngine.activateCheckpoint(state, "checkpoint_4", 800_000, 20, Map.of(), route);
        assertTrue(last.ok());
        // default patrolRounds=1: one pass through the route ends the shift
        assertFalse(state.duty);
        assertEquals("patrol_complete", state.lastEndReason);
        assertTrue(last.events().stream().anyMatch(e -> e.type().equals("patrol_complete")));
        assertTrue(last.events().stream().anyMatch(e -> e.type().equals("duty_ended")));
    }

    @Test
    void freeBeatShiftIsOpenEndedEvenWithConfiguredRounds() {
        StrajaPolicies free = new StrajaPolicies();
        free.patrolRounds = 1; // ignored under FREE_BEAT — presence is open-ended
        GuardState state = new GuardState();
        state.rank = Rank.STAGIAR.level();
        state.invited = true;
        state.quizPassed = true;
        assertTrue(DutyEngine.startDuty(state, ROUTE, 0, Map.of(), free).ok());
        assertEquals(0, state.requiredRounds, "no round quota on a presence shift");
        for (int i = 0; i < 3; i++) {
            DutyEngine.activateCheckpoint(state, ROUTE.get(i), 60_000, 20, Map.of(), free);
            DutyEngine.tickDuty(state, 60_000 + DutyEngine.DEFAULT_UNLOCK_MINUTES * DutyEngine.MINUTE_MS + 1, 20, Map.of(), free, null);
        }
        Result last = DutyEngine.activateCheckpoint(state, "checkpoint_4", 800_000, 20, Map.of(), free);
        assertTrue(last.ok());
        assertTrue(state.duty, "a completed lap is a round event, not an ending");
        assertEquals(1, state.patrolRounds);
        assertTrue(last.events().stream().anyMatch(e -> e.type().equals("patrol_round_complete")));
        assertFalse(last.events().stream().anyMatch(e -> e.type().equals("duty_ended")));
    }

    @Test
    void emergencyRequiredRoundsStillEndsFreeBeatShift() {
        GuardState state = juniorOnDuty(); // FREE_BEAT default
        // Emergency snapshot arrives after start (GuardService writes it).
        state.requiredRounds = 1;
        for (int i = 0; i < 3; i++) {
            DutyEngine.activateCheckpoint(state, ROUTE.get(i), 60_000, 20, Map.of(), POLICY);
            DutyEngine.tickDuty(state, 60_000 + DutyEngine.DEFAULT_UNLOCK_MINUTES * DutyEngine.MINUTE_MS + 1, 20, Map.of(), POLICY, null);
        }
        Result last = DutyEngine.activateCheckpoint(state, "checkpoint_4", 800_000, 20, Map.of(), POLICY);
        assertTrue(last.ok());
        assertFalse(state.duty, "an emergency round quota ends the shift explicitly");
        assertEquals("patrol_complete", state.lastEndReason);
    }

    @Test
    void zeroRequiredRoundsLoopsIndefinitely() {
        StrajaPolicies looping = new StrajaPolicies();
        looping.patrolRounds = 0;
        looping.patrolMaxMinutes = 0; // disable the cap for the loop contract
        GuardState state = new GuardState();
        state.rank = Rank.STAGIAR.level();
        assertTrue(DutyEngine.startDuty(state, ROUTE, 0, Map.of(), looping).ok());
        for (int i = 0; i < 3; i++) {
            DutyEngine.activateCheckpoint(state, ROUTE.get(i), 60_000, 20, Map.of(), looping);
            DutyEngine.tickDuty(state, 60_000 + DutyEngine.DEFAULT_UNLOCK_MINUTES * DutyEngine.MINUTE_MS + 1, 20, Map.of(), looping, null);
        }
        Result last = DutyEngine.activateCheckpoint(state, "checkpoint_4", 800_000, 20, Map.of(), looping);
        assertTrue(last.ok());
        // §8 legacy loop: duty continues, round counter bumps, checkpoint_1 is next
        assertTrue(state.duty);
        assertEquals(1, state.patrolRounds);
        assertEquals(0, state.patrolIndex);
        assertEquals("WAITING", state.patrolState);
        assertTrue(last.events().stream().anyMatch(e -> e.type().equals("patrol_round_complete")));

        long nextActive = 800_000 + DutyEngine.DEFAULT_UNLOCK_MINUTES * DutyEngine.MINUTE_MS;
        DutyEngine.tickDuty(state, nextActive + 1, 20, Map.of(), looping, null);
        assertEquals("ACTIVE", state.patrolState);
        assertNotNull(state.deadlineAt);
        Result wrong = DutyEngine.activateCheckpoint(state, "checkpoint_2", nextActive + 1, 20, Map.of(), looping);
        assertFalse(wrong.ok());
        assertEquals("wrong_checkpoint", wrong.code());
    }

    @Test
    void patrolTimeCapEndsNormalDuty() {
        StrajaPolicies route = new StrajaPolicies();
        route.dutyRouteMode = "ROUTE";
        GuardState state = new GuardState();
        state.rank = Rank.STAGIAR.level();
        state.invited = true;
        state.quizPassed = true;
        DutyEngine.startDuty(state, ROUTE, 0, Map.of(), route);
        state.dutyStartedAt = 0L;
        var result = DutyEngine.tickDuty(state,
                route.patrolMaxMinutes * DutyEngine.MINUTE_MS, 20, Map.of(), route, null);
        assertFalse(state.duty);
        assertEquals("patrol_time_cap", state.lastEndReason);
        assertTrue(result.events().stream().anyMatch(e -> e.type().equals("duty_ended")));
    }

    @Test
    void freeBeatShiftIsABoundedPresencePeriod() {
        GuardState state = juniorOnDuty(); // FREE_BEAT default
        state.dutyStartedAt = 0L;
        // Well past the route-mode patrol cap — a presence shift keeps going.
        var result = DutyEngine.tickDuty(state,
                (POLICY.patrolMaxMinutes + 5L) * DutyEngine.MINUTE_MS, 20, Map.of(), POLICY, null);
        assertTrue(state.duty, "presence shifts end only on explicit paths");
        assertFalse(result.events().stream().anyMatch(e -> e.type().equals("duty_ended")));
    }

    @Test
    void patrolTimeCapIgnoresFreeDuty() {
        GuardState state = new GuardState();
        state.rank = Rank.LOCOTENENT.level();
        assertTrue(DutyEngine.startFreeDuty(state, 0, POLICY, false).ok());
        DutyEngine.tickDuty(state,
                (POLICY.patrolMaxMinutes + 5L) * DutyEngine.MINUTE_MS, 36, Map.of(), POLICY, null);
        assertTrue(state.duty, "free shifts are not bounded by the patrol cap");
    }

    @Test
    void requisitionAccruesPerServiceBlock() {
        GuardState state = juniorOnDuty();
        DutyEngine.accrue(state, 30 * DutyEngine.MINUTE_MS, 16, POLICY);
        assertEquals(3, state.serviceBlocks);
        assertEquals(3L * POLICY.requisitionPointsPerBlock, state.requisitionPoints,
                "spendable requisition accrues alongside promotion blocks");
    }

    @Test
    void deadlineTimeoutEndsDuty() {
        StrajaPolicies route = new StrajaPolicies();
        route.dutyRouteMode = "ROUTE";
        GuardState state = new GuardState();
        state.rank = Rank.STAGIAR.level();
        state.invited = true;
        state.quizPassed = true;
        DutyEngine.startDuty(state, ROUTE, 0, Map.of(), route);
        long deadline = state.deadlineAt;
        var result = DutyEngine.tickDuty(state, deadline, 20, Map.of(), route, null);
        assertFalse(state.duty);
        assertEquals("checkpoint_timeout", state.lastEndReason);
        assertTrue(result.events().stream().anyMatch(e -> e.type().equals("duty_ended")));
    }

    @Test
    void freeBeatMissedCheckpointNeverEndsDuty() {
        GuardState state = juniorOnDuty(); // POLICY defaults to FREE_BEAT
        long deadline = state.deadlineAt;
        var result = DutyEngine.tickDuty(state, deadline, 20, Map.of(), POLICY, null);
        assertTrue(state.duty, "a missed beat is a reminder, not a termination");
        assertNull(state.deadlineAt);
        assertNull(state.lastEndReason);
        assertTrue(result.events().stream().anyMatch(e -> e.type().equals("checkpoint_missed")));
        assertFalse(result.events().stream().anyMatch(e -> e.type().equals("duty_ended")));
        // The beat stays active — arriving late still registers presence.
        var activation = DutyEngine.activateCheckpoint(state, ROUTE.get(0), deadline + 60_000,
                20, Map.of(), POLICY);
        assertTrue(activation.ok());
    }

    @Test
    void responseCreditPaysMultiplierInsideWindowOnly() {
        StrajaPolicies p = new StrajaPolicies();
        p.dutyResponseMultiplier = 2.0;
        GuardState state = juniorOnDuty();
        state.responseCreditUntil = 5 * DutyEngine.MINUTE_MS;
        // 10 minutes at Străjer 24/h: 5 base (2 coins) + 5 at 2× (4 coins) = 6
        DutyEngine.accrue(state, 10 * DutyEngine.MINUTE_MS, 24, p);
        assertEquals(6, state.unpaidSalary);
    }

    @Test
    void expiredResponseCreditPaysBaseRate() {
        StrajaPolicies p = new StrajaPolicies();
        p.dutyResponseMultiplier = 2.0;
        GuardState state = juniorOnDuty();
        state.responseCreditUntil = 0L; // already expired before the shift
        DutyEngine.accrue(state, 30 * DutyEngine.MINUTE_MS, 24, p);
        assertEquals(12, state.unpaidSalary, "expired credit earns the plain base rate");
    }

    @Test
    void endDutyClearsResponseCredit() {
        GuardState state = juniorOnDuty();
        state.responseCreditUntil = DutyEngine.MINUTE_MS * 60;
        DutyEngine.endDuty(state, "voluntary_stop", 60_000, 20, POLICY);
        assertNull(state.responseCreditUntil);
    }

    // ---------------------------------------------------------------- salary

    @Test
    void accrualQuantizesToGranularityAndCarriesRemainder() {
        GuardState state = juniorOnDuty();
        // 30 seconds < 60s granularity -> nothing consumed yet
        DutyEngine.accrue(state, 30_000, 60, POLICY);
        assertEquals(0, state.unpaidSalary);
        assertEquals(30_000, state.dutyRemainderMs, "sub-granularity time carries");
        // +60s -> 90s total -> one 60s chunk at 60/h -> 1 coin, 30s still carried
        DutyEngine.accrue(state, 90_000, 60, POLICY);
        assertEquals(1, state.unpaidSalary);
        assertEquals(30_000, state.dutyRemainderMs);
    }

    @Test
    void hourlyWageAccruesProportionally() {
        GuardState state = juniorOnDuty();
        // 30 real minutes at Străjer rate 24/h -> 12 Bronze (§10 acceptance)
        DutyEngine.accrue(state, 30 * DutyEngine.MINUTE_MS, 24, POLICY);
        assertEquals(12, state.unpaidSalary);
    }

    @Test
    void promotionMidShiftChangesOnlyForwardAccrual() {
        GuardState state = juniorOnDuty();
        DutyEngine.accrue(state, 30 * DutyEngine.MINUTE_MS, 16, POLICY); // Stagiar 16/h -> 8
        assertEquals(8, state.unpaidSalary);
        state.rank = Rank.GUARD.level(); // promoted to Străjer
        DutyEngine.accrue(state, 60 * DutyEngine.MINUTE_MS, 24, POLICY); // +30min at 24/h -> +12
        assertEquals(20, state.unpaidSalary, "prior accrual is never retroactively changed");
    }

    @Test
    void subCoinFractionsCarryAcrossTicks() {
        GuardState state = juniorOnDuty();
        // Stagiar 16/h, 60s granularity: each chunk earns 16*60/3600 = 0.2667
        for (int i = 0; i < 4; i++) {
            DutyEngine.accrue(state, (i + 1) * 60_000L, 16, POLICY);
        }
        assertEquals(1, state.unpaidSalary, "4 chunks × 4/15 coin = 1.0667 -> 1 coin paid, rest carried");
        assertTrue(state.salaryCarryWork > 0, "the fraction is carried, not lost");
    }

    @Test
    void freeDutyAccruesSameHourlyWage() {
        GuardState state = new GuardState();
        state.rank = Rank.LOCOTENENT.level();
        state.invited = true;
        var started = DutyEngine.startFreeDuty(state, 0, POLICY, false);
        assertTrue(started.ok());
        // one real hour at Sergent 36/h
        DutyEngine.accrue(state, 3600_000L, 36, POLICY);
        assertEquals(36, state.unpaidSalary);
    }

    @Test
    void salaryCapSuppressesPayAboveDailyLimit() {
        GuardState state = juniorOnDuty();
        // 260 minutes of duty; cap is 240 paid minutes at 60/h -> 240 coins
        DutyEngine.accrue(state, 260 * DutyEngine.MINUTE_MS, 60, POLICY);
        assertEquals(240, state.unpaidSalary);
        assertEquals(26, state.serviceBlocks, "suppressed time still earns service credit");
    }

    @Test
    void accrualNowClampStopsIdlePay() {
        GuardState state = juniorOnDuty();
        // accrual timestamp clamped at grace boundary — later wall time doesn't pay
        DutyEngine.tickDuty(state, 300 * DutyEngine.MINUTE_MS, 20, Map.of(), POLICY, 60_000L);
        assertEquals(0, state.unpaidSalary);
    }

    // ---------------------------------------------------------------- resignation

    @Test
    void resignationLifecycle() {
        GuardState state = juniorOnDuty();
        DutyEngine.endDuty(state, "test", 10_000, 20, POLICY);

        Result start = DutyEngine.beginResignation(state, 10_000, 15);
        assertTrue(start.ok());
        assertEquals(10_000 + 15 * DutyEngine.MINUTE_MS, state.resignationDeadlineAt);

        // too early to confirm
        assertEquals("resignation_wait",
                DutyEngine.completeResignation(state, 10_000, 7L * 24 * 3600 * 1000).code());

        Result done = DutyEngine.completeResignation(state,
                10_000 + 16 * DutyEngine.MINUTE_MS, 7L * 24 * 3600 * 1000);
        assertTrue(done.ok());
        assertTrue(state.resigned);
        assertEquals(0, state.rank);
        assertFalse(state.invited);
        assertEquals(Rank.STAGIAR.level(), state.formerRank);
    }

    @Test
    void cancelResignationRestoresState() {
        GuardState state = new GuardState();
        state.rank = Rank.GUARD.level();
        DutyEngine.beginResignation(state, 0, 15);
        Result cancelled = DutyEngine.cancelResignation(state);
        assertTrue(cancelled.ok());
        assertFalse(state.resignationPending);
        assertNull(state.resignationDeadlineAt);
    }

    // ---------------------------------------------------------------- special duty

    @Test
    void specialDutySuspendsPatrolAndResumes() {
        GuardState state = juniorOnDuty();
        Result started = DutyEngine.startSpecial(state, "dwurdy", 5_000, 20, POLICY);
        assertTrue(started.ok());
        assertEquals("SPECIAL", state.mode);
        assertNull(state.deadlineAt);

        // ticking during special duty must not time out the patrol
        DutyEngine.tickDuty(state, 500L * DutyEngine.MINUTE_MS, 20, Map.of(), POLICY, null);
        assertTrue(state.duty);

        Result resumed = DutyEngine.resumeSpecial(state, 600L * DutyEngine.MINUTE_MS, 20, POLICY);
        assertTrue(resumed.ok());
        assertEquals("NORMAL", state.mode);
        assertEquals("ACTIVE", state.patrolState);
        assertNotNull(state.deadlineAt);
    }

    @Test
    void canAuthorizeRules() {
        // commissioner flag (computed by PlayerService) bypasses rank rules
        assertTrue(DutyEngine.canAuthorize(true, "dwurdy", 0, "guard1", 2, "special_duty"));
        assertTrue(DutyEngine.canAuthorize(true, "someone", 0, "other", 2, "any_action"));
        // lieutenant for a lower-ranked different target
        assertTrue(DutyEngine.canAuthorize(false, "lt", 4, "guard1", 2, "special_duty"));
        // lieutenant cannot authorize self
        assertFalse(DutyEngine.canAuthorize(false, "lt", 4, "lt", 4, "special_duty"));
        // junior cannot authorize
        assertFalse(DutyEngine.canAuthorize(false, "jr", 1, "guard1", 1, "any_action"));
        // names alone never confer commissioner authority
        assertFalse(DutyEngine.canAuthorize(false, "dwurdy", 0, "guard1", 2, "special_duty"));
    }

    @Test
    void toCoinsBreaksDownLargestFirst() {
        var coins = new TreeMap<>(Map.of(1, "b", 64, "r", 4096, "s", 262144, "g"));
        var result = DutyEngine.toCoins(2543, coins);
        assertEquals(List.of(64, 39), List.of(result.get(0)[0], result.get(0)[1]));
        assertEquals(List.of(1, 47), List.of(result.get(1)[0], result.get(1)[1]));
        assertTrue(DutyEngine.toCoins(0, coins).isEmpty());
    }
}
