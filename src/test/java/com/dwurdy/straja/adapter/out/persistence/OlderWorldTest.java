package com.dwurdy.straja.adapter.out.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwurdy.straja.application.service.NpcAdminService;
import com.dwurdy.straja.config.StrajaLanguage;
import com.dwurdy.straja.domain.model.ArmyOperation;
import com.dwurdy.straja.domain.model.CareerGrade;
import com.dwurdy.straja.domain.model.PolicyRegistry;
import com.dwurdy.straja.domain.model.StrajaPolicies;
import com.dwurdy.straja.domain.model.Tr;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Worlds and configs written by Straja 1.1.2 and older hold Romanian names.
 * They must open unchanged, and what this version writes must still open in 1.1.2.
 */
class OlderWorldTest {
    @TempDir
    Path configDir;

    @AfterEach
    void restoreSourceLanguage() {
        Tr.reset();
    }

    @Test
    void careerGradesKeepTheirSavedNames() {
        var saved = List.of("MILITARY_STAGIAR", "MILITARY_STRAJER", "MILITARY_SERGEANT", "PROFESSIONAL_ZILIER",
                "PROFESSIONAL_MESERIAS", "PROFESSIONAL_MESTER", "OFFICER_LOCOTENENT", "OFFICER_CAPITAN",
                "OFFICER_MAIOR", "OFFICER_COLONEL");
        assertEquals(saved.size(), CareerGrade.values().length);
        for (int i = 0; i < saved.size(); i++) {
            CareerGrade grade = CareerGrade.values()[i];
            assertEquals("\"" + saved.get(i) + "\"", JsonBackedStore.GSON.toJson(grade));
            assertEquals(grade, JsonBackedStore.GSON.fromJson("\"" + saved.get(i) + "\"", CareerGrade.class));
            assertEquals(grade, JsonBackedStore.GSON.fromJson("\"" + grade.name() + "\"", CareerGrade.class));
        }
    }

    @Test
    void armyOperationsKeepTheirSavedNames() {
        var saved = Map.of(ArmyOperation.Kind.TRAINING, "INSTRUCTIE", ArmyOperation.Kind.PATROL, "PATRULA",
                ArmyOperation.Kind.EXERCISE, "EXERCITIU");
        saved.forEach((kind, name) -> {
            assertEquals("\"" + name + "\"", JsonBackedStore.GSON.toJson(kind));
            assertEquals(kind, JsonBackedStore.GSON.fromJson("\"" + name + "\"", ArmyOperation.Kind.class));
            assertEquals(kind, ArmyOperation.Kind.byName(name.toLowerCase(java.util.Locale.ROOT)));
            assertEquals(kind, ArmyOperation.Kind.byName(kind.name()));
        });
    }

    @Test
    void npcRolesAnswerToBothNamesAndSaveTheOldOne() {
        assertEquals("comandant", NpcAdminService.roleId("commander"));
        assertEquals("comandant", NpcAdminService.roleId("comandant"));
        assertEquals("patrulier", NpcAdminService.roleId("patrol_guard"));
        assertEquals("jailer", NpcAdminService.roleId("jailer"));
        assertTrue(NpcAdminService.roleNames().contains("commander"));
        assertTrue(!NpcAdminService.roleNames().contains("comandant"));
        for (String name : NpcAdminService.roleNames()) {
            assertTrue(NpcAdminService.KNOWN_ROLES.contains(NpcAdminService.roleId(name)), name);
        }
    }

    @Test
    void aRomanianConfigShowsEnglishOnAnEnglishServer() {
        StrajaLanguage.activate("en_us", configDir);
        var policies = new StrajaPolicies();
        policies.rankNames.putAll(Map.of(1, "Stagiar", 2, "Străjer", 3, "Locotenent", 4, "Căpitan"));
        policies.commissionerPrefix = "Comisaru'";
        policies.protocolActorName = "Suspectul";
        policies.mapTexts(Tr::data);
        assertEquals("Trainee", policies.rankName(1));
        assertEquals("Guard", policies.rankName(2));
        assertEquals("Lieutenant", policies.rankName(3));
        assertEquals("Captain", policies.rankName(4));
        assertEquals("Commissioner", policies.commissionerPrefix);
        assertEquals("Suspect", policies.protocolActorName);
    }

    @Test
    void everyConfigurableKeyWorksUnderItsOldNameToo() {
        var policies = new StrajaPolicies();
        for (String key : PolicyRegistry.keys().keySet()) {
            assertTrue(!PolicyRegistry.read(policies, key).isEmpty()
                    || PolicyRegistry.apply(policies, key, "x").ok(), key + " names no policy field");
        }
        assertTrue(PolicyRegistry.apply(policies, "rank.comisarTitle", "Marshal").ok());
        assertEquals("Marshal", PolicyRegistry.read(policies, "rank.commissionerTitle"));
        assertTrue(PolicyRegistry.apply(policies, "rank.meseriasNames", "1=Miner").ok());
        assertEquals("1=Miner", PolicyRegistry.read(policies, "rank.tradeRankNames"));
    }
}
