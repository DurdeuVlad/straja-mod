package com.dwurdy.straja.application.service;

import static org.junit.jupiter.api.Assertions.*;

import com.dwurdy.straja.application.StrajaContext;
import com.dwurdy.straja.application.port.out.PolicyOverrideStore;
import com.dwurdy.straja.domain.model.PolicyRegistry;
import com.dwurdy.straja.domain.model.StrajaPolicies;
import com.dwurdy.straja.support.Fakes;
import com.dwurdy.straja.support.Fakes.FixedClock;
import com.dwurdy.straja.support.Fakes.TestPlayer;
import com.dwurdy.straja.support.Fakes.TestServer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PolicyServiceTest {
    private static final class MemStore implements PolicyOverrideStore {
        final Map<String, String> map = new LinkedHashMap<>();
        @Override public Map<String, String> read() { return new LinkedHashMap<>(map); }
        @Override public boolean write(Map<String, String> overrides) { map.clear(); map.putAll(overrides); return true; }
        @Override public String describe() { return "test-policies.yaml"; }
    }

    private TestServer server;
    private StrajaContext ctx;
    private PlayerService players;
    private StrajaPolicies baseline;
    private MemStore store;
    private PolicyService policies;

    @BeforeEach
    void setUp() {
        server = new TestServer();
        ctx = Fakes.context(server, new FixedClock(0));
        players = new PlayerService(ctx);
        baseline = Fakes.policies();
        store = new MemStore();
        policies = new PolicyService(ctx, players, new AuditService(ctx), baseline, store);
    }

    private TestPlayer commissioner() { return server.add("dwurdy"); }

    @Test
    void setAppliesImmediatelyAndPersists() {
        TestPlayer c = commissioner();
        policies.set(c, "timers.quizCooldownMinutes", "25");
        assertEquals(25, ctx.policies().quizCooldownMinutes, "live policies updated without restart");
        assertEquals("25", store.map.get("timers.quizCooldownMinutes"), "override persisted");
        assertTrue(c.told("applied now"));
    }

    @Test
    void setValidatesStrictly() {
        TestPlayer c = commissioner();
        policies.set(c, "timers.quizCooldownMinutes", "zece");
        assertEquals(10, ctx.policies().quizCooldownMinutes, "malformed value leaves live value untouched");
        assertFalse(store.map.containsKey("timers.quizCooldownMinutes"));
        assertTrue(c.told("Invalid value"));

        policies.set(c, "fines.allowedAmounts", "10;abc;50");
        assertEquals(List.of(10, 25, 50, 100, 250, 500), ctx.policies().fineAllowedAmounts,
                "partially-malformed structured value rejected wholesale");
    }

    @Test
    void setRejectsUnknownKeys() {
        TestPlayer c = commissioner();
        policies.set(c, "identity.commissionerName", "mallory");
        assertEquals("dwurdy", ctx.policies().commissionerName,
                "identity fields are not runtime-overridable");
        assertTrue(c.told("Unknown key"));
    }

    @Test
    void resetRestoresBaselineValue() {
        TestPlayer c = commissioner();
        policies.set(c, "timers.quizCooldownMinutes", "25");
        policies.reset(c, "timers.quizCooldownMinutes");
        assertEquals(10, ctx.policies().quizCooldownMinutes, "baseline value restored");
        assertFalse(store.map.containsKey("timers.quizCooldownMinutes"));
        assertTrue(c.told("reset to the configured value: 10"));
    }

    @Test
    void mapAndQuizKeysRoundTrip() {
        TestPlayer c = commissioner();
        policies.set(c, "salary.perHour", "1=16;2=24;3=36;4=64");
        assertEquals(16, ctx.policies().salaryPerHour(1));
        assertEquals(64, ctx.policies().salaryPerHour(4));

        policies.set(c, "quiz.questions", "juramant|0|Cât timp ai?|30 minute;30");
        assertEquals(1, ctx.policies().quiz.size());
        assertTrue(ctx.policies().quiz.get(0).accepts("30"));
    }

    @Test
    void applyPersistedOverridesMergesOnBoot() {
        store.map.put("timers.foodCooldownMinutes", "5");
        store.map.put("timers.quizCooldownMinutes", "not-a-number");
        List<String> failed = policies.applyPersistedOverrides();
        assertEquals(5, ctx.policies().foodCooldownMinutes, "stored override applied");
        assertEquals(10, ctx.policies().quizCooldownMinutes, "malformed persisted value skipped");
        assertEquals(List.of("timers.quizCooldownMinutes"), failed);
    }

    /** An override saved by 1.1.2 is found, replaced and reset under the new name. */
    @Test
    void renamedKeysReplaceTheirOldOverride() {
        TestPlayer c = commissioner();
        store.map.put("rank.comisarTitle", "Marshal");
        assertEquals(List.of(), policies.applyPersistedOverrides());
        assertEquals("Marshal", ctx.policies().commissionerPrefix);
        policies.get(c, "rank.commissionerTitle");
        assertTrue(c.told("overridden in test-policies.yaml"));
        policies.set(c, "rank.commissionerTitle", "Sheriff");
        assertEquals(Map.of("rank.commissionerTitle", "Sheriff"), store.map);
        policies.reset(c, "rank.comisarTitle");
        assertEquals(Map.of(), store.map);
        assertEquals(baseline.commissionerPrefix, ctx.policies().commissionerPrefix);
    }

    @Test
    void onlyCommissionerOrOpMayEdit() {
        TestPlayer stranger = server.add("visitor");
        policies.set(stranger, "timers.quizCooldownMinutes", "25");
        assertEquals(10, ctx.policies().quizCooldownMinutes);
        assertTrue(stranger.told("Only the Commissioner"));
    }

    @Test
    void getShowsOverrideMarker() {
        TestPlayer c = commissioner();
        policies.get(c, "timers.quizCooldownMinutes");
        assertTrue(c.told("(default)"));
        policies.set(c, "timers.quizCooldownMinutes", "25");
        policies.get(c, "timers.quizCooldownMinutes");
        assertTrue(c.told("overridden in test-policies.yaml"));
    }

    @Test
    void rankNamesRoundTripAndApply() {
        assertEquals("Trainee", ctx.policies().rankName(1));
        assertEquals("Captain", ctx.policies().rankName(4));
        assertEquals("Civilian", ctx.policies().rankName(0), "unlisted levels fall back to the enum name");

        TestPlayer c = commissioner();
        policies.set(c, "rank.names", "1=Novice;2=Guard;3=Sergeant Major;4=Inspector");
        assertEquals("Novice", ctx.policies().rankName(1), "display override applied live");
        assertEquals("Sergeant Major", ctx.policies().rankName(3));
        assertEquals("1=Novice;2=Guard;3=Sergeant Major;4=Inspector", store.map.get("rank.names"));

        policies.reset(c, "rank.names");
        assertEquals("Trainee", ctx.policies().rankName(1), "reset restores TOML baseline");
    }

    @Test
    void changedSettingsReachTheRunningGameAndTheRestStays() {
        var heldByAnAdapter = ctx.policies().contrabandItems;
        ctx.policies().downedEnabled = false; // another mod takes over; the file still says true
        ctx.policies().commissionerUuid = "set-in-game";
        var fresh = Fakes.policies();
        fresh.quizEnabled = false;
        fresh.contrabandItems = new java.util.ArrayList<>(List.of("minecraft:tnt"));
        fresh.commissionerUuid = "typed-into-the-file";

        policies.refresh(fresh);

        assertFalse(ctx.policies().quizEnabled);
        assertEquals(List.of("minecraft:tnt"), heldByAnAdapter, "the same list object holds the new entries");
        assertFalse(ctx.policies().downedEnabled, "an unchanged setting keeps what the game made of it");
        assertEquals("set-in-game", ctx.policies().commissionerUuid, "who is in charge is read at start only");
    }

    @Test
    void anOverrideWinsUntilTheSettingItselfIsChanged() {
        policies.set(commissioner(), "rank.commissionerTitle", "Boss");
        assertEquals("Boss", policies.overrideOf("ranks.comisarTitle"));
        var fresh = Fakes.policies();
        fresh.commissionerPrefix = "Chief";
        policies.refresh(fresh);
        assertEquals("Boss", PolicyRegistry.read(ctx.policies(), "rank.commissionerTitle"));

        policies.forgetOverrides(List.of("ranks.comisarTitle"));
        assertTrue(store.map.isEmpty());
        assertNull(policies.overrideOf("ranks.comisarTitle"));
        assertNotEquals("Boss", PolicyRegistry.read(ctx.policies(), "rank.commissionerTitle"));
    }
}
