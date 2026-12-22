package com.dwurdy.straja.application.service;

import com.dwurdy.straja.adapter.out.persistence.SavedStores;
import com.dwurdy.straja.application.StrajaContext;
import com.dwurdy.straja.application.port.out.ItemView;
import com.dwurdy.straja.support.Fakes;
import com.dwurdy.straja.support.Fakes.FixedClock;
import com.dwurdy.straja.support.Fakes.TestPlayer;
import com.dwurdy.straja.support.Fakes.TestServer;
import com.dwurdy.straja.support.MemoryStore;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** #260: letters reach players directly, and wait safely when they can't. */
class LetterServiceTest {
    private final HashMap<String, MemoryStore> memory = new HashMap<>();
    private TestServer server;
    private FixedClock clock;
    private StrajaContext ctx;
    private LetterService letters;
    private TestPlayer officer;
    private TestPlayer citizen;

    @BeforeEach
    void setup() {
        server = new TestServer();
        clock = new FixedClock(1_000_000L);
        ctx = Fakes.context(server, clock);
        letters = restart();
        officer = server.add("officer");
        citizen = server.add("citizen");
    }

    /** A fresh service over the same saved data, as after a server restart. */
    private LetterService restart() {
        return new LetterService(new SavedStores.Letters(
                name -> memory.computeIfAbsent(name, k -> new MemoryStore())),
                server, clock, new AuditService(ctx));
    }

    private int waiting() {
        return new SavedStores.Letters(name -> memory.computeIfAbsent(name, k -> new MemoryStore()))
                .read().letters.size();
    }

    private void hold(TestPlayer player, ItemView stack) {
        player.inventory.slots.set(0, stack);
        player.selectedSlot = 0;
    }

    private void fill(TestPlayer player) {
        for (int i = 0; i < player.inventory.slots(); i++) {
            player.inventory.slots.set(i, new ItemView("minecraft:dirt", 64, 64, Map.of()));
        }
    }

    @Test
    void onlinePlayerGetsTheLetterAtOnce() {
        assertTrue(letters.sendTemplate(officer, "citizen", "summons"));
        assertEquals(1, citizen.books.size());
        assertTrue(citizen.books.get(0).contains("citizen"));
        assertEquals(0, waiting());
    }

    @Test
    void prototypeTemplateNamesStillWork() {
        assertTrue(letters.sendTemplate(officer, "citizen", "interogatoriu"));
        assertEquals(1, citizen.books.size());
    }

    @Test
    void unknownTemplateSendsNothing() {
        assertFalse(letters.sendTemplate(officer, "citizen", "nonsense"));
        assertEquals(0, waiting());
        assertTrue(citizen.books.isEmpty());
    }

    @Test
    void offlineLetterSurvivesARestartAndArrivesOnce() {
        citizen.online = false;
        letters.sendTemplate(officer, "citizen", "order");
        assertEquals(1, waiting());

        letters = restart();
        citizen.online = true;
        assertEquals(1, letters.deliverTo(citizen));
        assertEquals(0, letters.deliverTo(citizen));
        assertEquals(1, citizen.books.size());
    }

    @Test
    void fullInventoryKeepsTheLetterUntilThereIsRoom() {
        fill(citizen);
        letters.sendTemplate(officer, "citizen", "project");
        assertTrue(citizen.books.isEmpty());
        assertTrue(citizen.spilled.isEmpty());

        citizen.inventory.slots.set(3, ItemView.EMPTY);
        for (int i = 0; i < 200; i++) letters.tick();
        assertEquals(1, citizen.books.size());
        assertEquals(0, waiting());
    }

    @Test
    void heldStackLeavesTheSenderAndArrivesWhole() {
        hold(officer, new ItemView("minecraft:diamond", 5, 64, Map.of()));
        assertTrue(letters.sendHeld(officer, "citizen"));
        assertTrue(officer.mainHand().isEmpty());
        assertTrue(citizen.inventory.slots.stream()
                .anyMatch(s -> s.id().equals("minecraft:diamond") && s.count() == 5));
    }

    @Test
    void emptyHandSendsNothing() {
        assertFalse(letters.sendHeld(officer, "citizen"));
        assertEquals(0, waiting());
    }

    @Test
    void cancellingAParcelReturnsItToTheSender() {
        citizen.online = false;
        hold(officer, new ItemView("minecraft:diamond", 5, 64, Map.of()));
        letters.sendHeld(officer, "citizen");
        assertEquals(1, letters.cancel(officer, "citizen"));
        assertEquals(0, waiting());
        assertTrue(officer.inventory.slots.stream()
                .anyMatch(s -> s.id().equals("minecraft:diamond") && s.count() == 5));
    }

    @Test
    void cancelMatchesOnlyWhatWasNamed() {
        citizen.online = false;
        letters.sendTemplate(officer, "citizen", "order");
        letters.sendTemplate(officer, "somebody", "order");
        assertEquals(0, letters.cancel(officer, "nobody"));
        assertEquals(1, letters.cancel(officer, "somebody"));
        assertEquals(1, waiting());
        assertEquals(1, letters.cancel(officer, "all"));
        assertEquals(0, waiting());
    }

    @Test
    void longTextIsSplitIntoPagesWithoutLosingWords() {
        String body = "cuvant ".repeat(150).strip();
        List<String> pages = LetterService.paginate(body);
        assertTrue(pages.size() > 1);
        assertTrue(pages.stream().allMatch(p -> p.length() <= 240));
        assertEquals(body, String.join(" ", pages));
    }
}
