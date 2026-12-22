package com.dwurdy.straja.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwurdy.straja.config.StrajaLanguage;
import com.dwurdy.straja.domain.model.StrajaPolicies;
import com.dwurdy.straja.domain.model.Tr;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Every message the server writes has English text, and the language setting picks it. */
class ServerTextTest {
    private static final Path SOURCES = Path.of("src/main/java/com/dwurdy/straja");
    private static final String LITERAL = "\"((?:[^\"\\\\]|\\\\.)*)\"";
    private static final Pattern MARKED = Pattern.compile(
            "Tr\\.[tn]\\(\\s*(" + LITERAL + "(?:\\s*\\+\\s*" + LITERAL + ")*)\\s*([,)])");
    private static final Pattern ANY_LITERAL = Pattern.compile(LITERAL);
    private static final Pattern PLACEHOLDER = Pattern.compile("%s|%\\d\\$s|\\{\\w+}");
    private static final Pattern ROMANIAN = Pattern.compile("[ăâîșțĂÂÎȘȚşţ]");

    /** Sources whose Romanian literals are not shown as they stand. */
    private static final List<String> EXEMPT = List.of(
            "DecisionWords.java",      // accepted input words
            "StrajaPolicies.java",     // defaults, translated by mapTexts
            "StrajaServerConfig.java", // comments that name the Romanian ranks
            "TestCommands.java", "DebugCommands.java"); // maintainer tools

    @TempDir
    Path configDir;

    @AfterEach
    void restoreSourceLanguage() {
        Tr.reset();
    }

    /** Without a name the player reads the raw key, such as item.straja.official_document. */
    @Test
    void everyItemHasANameInBothLanguages() throws IOException {
        Path assets = Path.of("src/main/resources/assets/straja");
        for (String language : List.of("en_us", "ro_ro")) {
            var names = com.google.gson.JsonParser.parseString(
                    Files.readString(assets.resolve("lang/" + language + ".json"))).getAsJsonObject();
            var missing = new TreeSet<String>();
            try (var models = Files.list(assets.resolve("models/item"))) {
                models.map(model -> model.getFileName().toString().replace(".json", ""))
                        .filter(id -> !names.has("item.straja." + id) && !names.has("block.straja." + id))
                        .forEach(missing::add);
            }
            assertTrue(missing.isEmpty(), () -> "No name in " + language + ".json for " + missing);
        }
    }

    @Test
    void everyMessageHasEnglishText() throws IOException {
        var missing = new TreeSet<String>();
        for (Path file : sources()) {
            Matcher marked = MARKED.matcher(Files.readString(file));
            while (marked.find()) {
                String message = unquote(marked.group(1));
                if (!StrajaLanguage.english().containsKey(message)) {
                    missing.add(file.getFileName() + ": " + message);
                }
            }
        }
        assertTrue(missing.isEmpty(), () -> "No English text in data/straja/text/en_us.json for:\n"
                + String.join("\n", missing));
    }

    @Test
    void englishTextKeepsThePlaceholders() {
        StrajaLanguage.english().forEach((message, english) ->
                assertEquals(placeholders(message), placeholders(english), message));
    }

    @Test
    void englishTextHasNoRomanianLeft() {
        StrajaLanguage.english().forEach((message, english) ->
                assertTrue(!ROMANIAN.matcher(english).find(), english));
    }

    @Test
    void romanianTextIsNeverShownWithoutTranslation() throws IOException {
        var unmarked = new TreeSet<String>();
        for (Path file : sources()) {
            if (EXEMPT.contains(file.getFileName().toString())) continue;
            String code = stripComments(Files.readString(file));
            Matcher literal = ANY_LITERAL.matcher(MARKED.matcher(code).replaceAll("Tr("));
            while (literal.find()) {
                if (ROMANIAN.matcher(literal.group(1)).find()) {
                    unmarked.add(file.getFileName() + ": " + literal.group(1));
                }
            }
        }
        unmarked.removeAll(NOT_SHOWN);
        assertTrue(unmarked.isEmpty(), () -> "Pass this text through Tr.t:\n" + String.join("\n", unmarked));
    }

    /** Romanian without diacritics slips past the check above, such as "INFORMARE" or "<nume>". */
    @Test
    void adminHelpMarksEveryRomanianWord() throws IOException {
        var romanian = new TreeSet<String>();
        StrajaLanguage.english().keySet().forEach(message -> romanian.addAll(words(message)));
        StrajaLanguage.english().values().forEach(message -> romanian.removeAll(words(message)));
        // Romanian command names that work beside the English ones.
        romanian.removeAll(List.of("regulament", "ajutor", "recrute", "demisie"));

        var unmarked = new TreeSet<String>();
        Path help = SOURCES.resolve("adapter/in/command/AdminCommandHelp.java");
        String code = stripComments(Files.readString(help));
        Matcher literal = ANY_LITERAL.matcher(MARKED.matcher(code).replaceAll("Tr("));
        while (literal.find()) {
            if (literal.group(1).startsWith("straja.")) continue; // keys of the language files
            if (words(literal.group(1)).stream().anyMatch(romanian::contains)) unmarked.add(literal.group(1));
        }
        assertTrue(unmarked.isEmpty(), () -> "Mark this text with Tr.n:\n" + String.join("\n", unmarked));
        assertTrue(code.contains("Tr.t(entry.syntax())"), "the command line itself is translated");
    }

    /** Words that are compared or stored, never shown as they stand. */
    private static final List<String> NOT_SHOWN = List.of(
            "ArchiveStore.java: NOTĂ", "GuardService.java: niciună",
            "MissionService.java: străjer", "MissionService.java: căpitan");

    @Test
    void placeholdersAreFilledInEveryLanguage() {
        assertEquals("Fugitivii: 3", Tr.t("Fugitivii: %s", 3));
        Tr.use("en_us", Map.of("Fugitivii: %s din %s, 100%", "Of %2$s, %1$s fugitives, 100%"), Map.of());
        assertEquals("Of 5, 3 fugitives, 100%", Tr.t("Fugitivii: %s din %s, 100%", 3, 5));
        assertEquals("fără text: 1", Tr.t("fără text: %s", 1));
    }

    @Test
    void shippedNamesFollowTheLanguageAndCustomNamesStay() {
        StrajaLanguage.activate("en_us", configDir);
        var policies = new StrajaPolicies();
        policies.rankNames.put(5, "Sheriff");
        policies.mapTexts(Tr::data);
        assertEquals("Trainee", policies.rankName(1));
        assertEquals("Sheriff", policies.rankName(5));
        assertTrue(policies.jobDefs.get(0).startsWith("kitchen|Kitchen|minecraft:bread:4|"));

        // The config file ships in English: a Romanian server still reads Romanian.
        StrajaLanguage.activate("ro_ro", configDir);
        policies.mapTexts(Tr::data);
        assertEquals("Stagiar", policies.rankName(1));
        assertEquals("Sheriff", policies.rankName(5));
        assertTrue(policies.jobDefs.get(0).startsWith("kitchen|Bucătărie|"));
    }

    @Test
    void quizAcceptsTheAnswerItAsksForInBothLanguages() {
        StrajaLanguage.activate("en_us", configDir);
        var policies = new StrajaPolicies();
        policies.mapTexts(Tr::data);
        var questions = new ArrayList<>(policies.quiz);
        questions.addAll(policies.trainingQuiz);
        Pattern asked = Pattern.compile("\\(write: (.+)\\)$");
        for (var item : questions) {
            Matcher answer = asked.matcher(item.question());
            assertTrue(answer.find(), item.question());
            assertTrue(item.accepts(answer.group(1)), item.question());
        }
        assertTrue(policies.quiz.get(0).accepts("comisarul"));
    }

    @Test
    void ownerFileRewordsMessagesAndAddsLanguages() throws IOException {
        Path lang = Files.createDirectories(configDir.resolve("straja/lang"));
        Files.writeString(lang.resolve("de_de.json"), "{\"Trainee\": \"Rekrut\"}");
        StrajaLanguage.activate("de_de", configDir);
        assertEquals("Rekrut", Tr.t("Stagiar"));
        assertEquals("Guard", Tr.t("Străjer"));

        Files.writeString(lang.resolve("en_us.json"), "{\"Guard\": \"Officer\"}");
        StrajaLanguage.activate("en_us", configDir);
        assertEquals("Officer", Tr.t("Străjer"));

        Files.writeString(lang.resolve("en_us.json"), "{ not json");
        StrajaLanguage.activate("en_us", configDir);
        assertEquals("Guard", Tr.t("Străjer"));
    }

    private static List<Path> sources() throws IOException {
        try (var files = Files.walk(SOURCES)) {
            return files.filter(file -> file.toString().endsWith(".java")).sorted().toList();
        }
    }

    private static List<String> placeholders(String text) {
        Matcher found = PLACEHOLDER.matcher(text);
        var result = new ArrayList<String>();
        while (found.find()) result.add(found.group().replaceAll("^%\\d\\$s$", "%s"));
        result.sort(null);
        return result;
    }

    private static List<String> words(String text) {
        return Pattern.compile("\\p{L}{4,}").matcher(text.toLowerCase(java.util.Locale.ROOT)).results()
                .map(java.util.regex.MatchResult::group).toList();
    }

    private static String unquote(String literals) {
        var text = new StringBuilder();
        Matcher literal = ANY_LITERAL.matcher(literals);
        while (literal.find()) text.append(literal.group(1).translateEscapes());
        return text.toString();
    }

    private static String stripComments(String code) {
        return code.replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("(?m)(^|\\s)//.*$", "");
    }
}
