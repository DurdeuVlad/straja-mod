package com.dwurdy.straja.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class SettingTextTest {
    @AfterEach
    void forgetTags() {
        IdPatterns.useTags((tag, id) -> false);
    }

    @Test
    void valuesAreReadAsTheKindTheSettingHolds() {
        assertEquals(false, SettingText.read("off", true));
        assertEquals(7, SettingText.read(" 7 ", 1));
        assertEquals(2.5, SettingText.read("2.5", 1.0));
        assertEquals("", SettingText.read("\"\"", "x"));
        assertEquals(List.of(), SettingText.read("[]", List.of("a")));
        assertEquals(List.of("a", "b c"), SettingText.read("a; b c;", List.of("x")));
        assertEquals(List.of(3, 5), SettingText.read("3;5", List.of(1)));
        assertThrows(IllegalArgumentException.class, () -> SettingText.read("maybe", true));
        assertThrows(NumberFormatException.class, () -> SettingText.read("1.5", 1));
        assertThrows(NumberFormatException.class, () -> SettingText.read("NaN", 1.0));
    }

    @Test
    void everyDefaultOfTheExamSurvivesWritingAndReading() {
        var exam = StrajaPolicies.formatQuiz(new StrajaPolicies().quiz);
        assertTrue(exam.size() > 1);
        assertEquals(exam, SettingText.read(SettingText.write(exam), exam));
    }

    @Test
    void orderMattersOnlyWhereItMeansSomething() {
        assertTrue(SettingText.same(List.of("1=a", "2=b"), List.of("2=b", "1=a")));
        assertFalse(SettingText.same(List.of("1=a", "2=b"), List.of("1=a", "2=c")));
        assertFalse(SettingText.same(List.of("a", "b"), List.of("b", "a")));
    }

    @Test
    void addingAPairReplacesTheOldValueOfThatKey() {
        assertEquals(List.of("1=30", "2=5"),
                SettingText.with(List.of("1=25", "2=5"), "1=30", List.of("1=25", "2=5")));
        // A kit has several lines for one rank, so a new line is added there.
        assertEquals(List.of("1=a", "1=b", "1=c"),
                SettingText.with(List.of("1=a", "1=b"), "1=c", List.of("1=a", "1=b")));
        assertEquals(List.of("x"), SettingText.with(List.of("x"), "x", List.of()));
    }

    @Test
    void entriesAreRemovedByTextOrByKey() {
        assertEquals(List.of("b"), SettingText.without(List.of("a", "b"), "a"));
        assertEquals(List.of("2=5"), SettingText.without(List.of("1=25", "2=5"), "1"));
        assertNull(SettingText.without(List.of("a"), "z"));
    }

    @Test
    void listsOfItemsTakeIdsTagsAndWildcards() {
        IdPatterns.useTags((tag, id) -> tag.equals("minecraft:logs") && id.equals("minecraft:oak_log"));
        assertTrue(IdPatterns.matches(List.of("minecraft:dirt"), "minecraft:dirt"));
        assertFalse(IdPatterns.matches(List.of("minecraft:dirt"), "minecraft:dirt_path"));
        assertTrue(IdPatterns.matches(List.of("#minecraft:logs"), "minecraft:oak_log"));
        assertFalse(IdPatterns.matches(List.of("#minecraft:logs"), "minecraft:stone"));
        assertTrue(IdPatterns.matches(List.of("create:*"), "create:cogwheel"));
        assertTrue(IdPatterns.matches(List.of("*"), "create:cogwheel"));
        assertEquals(9, IdPatterns.value(Map.of("minecraft:*", 1, "minecraft:gold_ingot", 9),
                "minecraft:gold_ingot", 0));
        assertEquals(1, IdPatterns.value(Map.of("minecraft:*", 1), "minecraft:stone", 0));
    }
}
