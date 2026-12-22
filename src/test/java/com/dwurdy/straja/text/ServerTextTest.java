package com.dwurdy.straja.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwurdy.straja.config.StrajaLanguage;
import com.dwurdy.straja.domain.model.StrajaPolicies;
import com.dwurdy.straja.domain.model.Tr;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The server writes English unless a translation is asked for, and every shipped translation is complete. */
class ServerTextTest {
    private static final Path SOURCES = Path.of("src/main/java/com/dwurdy/straja");
    private static final String LITERAL = "\"((?:[^\"\\\\]|\\\\.)*)\"";
    private static final Pattern MARKED = Pattern.compile(
            "Tr\\.[tn]\\(\\s*(" + LITERAL + "(?:\\s*\\+\\s*" + LITERAL + ")*)\\s*([,)])");
    private static final Pattern ANY_LITERAL = Pattern.compile(LITERAL);
    private static final Pattern PLACEHOLDER = Pattern.compile("%s|%\\d\\$s|\\{\\w+}");
    private static final Pattern ROMANIAN = Pattern.compile("[ăâîșțĂÂÎȘȚşţ]");

    @TempDir
    Path configDir;

    @AfterEach
    void restoreSourceLanguage() {
        Tr.reset();
    }

    /** Without a name the player reads the raw key, such as item.straja.official_document. */
    @Test
    void everyItemHasANameInEveryLanguage() throws IOException {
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

    /** A catalog file nobody lists is never loaded; a listed one without a file stops the server. */
    @Test
    void everyTranslationFileIsShipped() throws IOException {
        for (String folder : List.of("data/straja/text", "assets/straja/lang", "data/straja/manual")) {
            try (var files = Files.list(Path.of("src/main/resources").resolve(folder))) {
                var languages = files.map(file -> file.getFileName().toString().replace(".json", ""))
                        .filter(language -> !language.equals(StrajaLanguage.ENGLISH)).sorted().toList();
                assertEquals(StrajaLanguage.TRANSLATIONS.stream().sorted().toList(), languages, folder);
            }
        }
    }

    @Test
    void everyMessageIsTranslated() throws IOException {
        var messages = messages();
        for (String language : StrajaLanguage.TRANSLATIONS) {
            var catalog = StrajaLanguage.shipped(language);
            var missing = messages.stream().filter(message -> !catalog.containsKey(message)).toList();
            assertTrue(missing.isEmpty(), () -> "No text in data/straja/text/" + language + ".json for:\n"
                    + String.join("\n", missing));
        }
    }

    /** Text that changed in the code leaves its old translation behind. */
    @Test
    void everyTranslationIsUsed() throws IOException {
        var used = new HashSet<>(messages());
        used.addAll(shippedPolicyTexts());
        for (String language : StrajaLanguage.TRANSLATIONS) {
            var unused = new TreeSet<>(StrajaLanguage.shipped(language).keySet());
            unused.removeAll(used);
            assertTrue(unused.isEmpty(), () -> "Not in the code, but in data/straja/text/" + language + ".json:\n"
                    + String.join("\n", unused));
        }
    }

    @Test
    void translationsKeepThePlaceholders() {
        for (String language : StrajaLanguage.TRANSLATIONS) {
            StrajaLanguage.shipped(language).forEach((message, text) ->
                    assertEquals(placeholders(message), placeholders(text), message));
        }
    }

    @Test
    void theSourceTextIsEnglish() throws IOException {
        var foreign = new TreeSet<String>();
        for (Path file : sources()) {
            if (file.getFileName().toString().equals("DecisionWords.java")) continue; // accepted input words
            Matcher literal = ANY_LITERAL.matcher(stripComments(Files.readString(file)));
            while (literal.find()) {
                if (ROMANIAN.matcher(literal.group(1)).find()) {
                    foreign.add(file.getFileName() + ": " + literal.group(1));
                }
            }
        }
        foreign.removeAll(ACCEPTED_INPUT);
        assertTrue(foreign.isEmpty(), () -> "Write this text in English and translate it in "
                + "data/straja/text/ro_ro.json:\n" + String.join("\n", foreign));
        for (String folder : List.of("assets/straja/lang", "data/straja/manual")) {
            String english = Files.readString(Path.of("src/main/resources").resolve(folder).resolve("en_us.json"));
            assertTrue(!ROMANIAN.matcher(english).find(), folder);
        }
    }

    /** Words a player or an old save may type or hold; never shown. */
    private static final List<String> ACCEPTED_INPUT = List.of(
            "GuardService.java: niciună", "MissionService.java: străjer", "MissionService.java: căpitan");

    @Test
    void placeholdersAreFilledInEveryLanguage() {
        assertEquals("Fugitives: 3", Tr.t("Fugitives: %s", 3));
        Tr.use("ro_ro", Map.of("ro_ro", Map.of("%s of %s fugitives, 100%", "Din %2$s, %1$s fugitivi, 100%")),
                Map.of());
        assertEquals("Din 5, 3 fugitivi, 100%", Tr.t("%s of %s fugitives, 100%", 3, 5));
        assertEquals("no text: 1", Tr.t("no text: %s", 1));
    }

    @Test
    void shippedNamesFollowTheLanguageAndCustomNamesStay() {
        StrajaLanguage.activate("en_us", configDir);
        var policies = new StrajaPolicies();
        policies.rankNames.put(1, "Stagiar"); // a config file written by 1.1.2 or older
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
    void quizAcceptsTheAnswerItAsksForInEveryLanguage() {
        for (String language : List.of("en_us", "ro_ro")) {
            StrajaLanguage.activate(language, configDir);
            var policies = new StrajaPolicies();
            policies.mapTexts(Tr::data);
            var questions = new ArrayList<>(policies.quiz);
            questions.addAll(policies.trainingQuiz);
            for (var item : questions) {
                assertTrue(item.question().matches(".+\\? a\\) .+ b\\) .+ c\\) .+"), item.question());
                assertEquals(1, List.of("a", "b", "c").stream().filter(item::accepts).count(), item.question());
            }
        }
    }

    /** The form shows a Romanian player the Romanian question, also on an English server. */
    @Test
    void quizAcceptsTheAnswerInThePlayersLanguage() {
        StrajaLanguage.activate("en_us", configDir);
        var policies = new StrajaPolicies();
        policies.mapTexts(Tr::data);
        assertTrue(policies.quiz.get(0).accepts("the commissioner"));
        assertTrue(policies.quiz.get(0).accepts("COMISARUL"));
        assertFalse(policies.quiz.get(0).accepts("temnicerul"));
    }

    /** One message can go to players of several languages; each reads it in their own. */
    @Test
    void aMessageIsSaidAgainInTheReadersLanguage() {
        Tr.use("en_us", Map.of("ro_ro", Map.of(
                "%s is now %s.", "%s este acum %s.",
                "Trainee", "Stagiar",
                "Shift over.", "Tura s-a încheiat.")), Map.of());

        String promoted = Tr.t("%s is now %s.", "Ana", Tr.t("Trainee"));
        assertEquals("Ana is now Trainee.", promoted);
        assertEquals("Ana este acum Stagiar.", Tr.in("ro_ro", () -> Tr.reword(promoted)));
        assertEquals("Ana is now Trainee.", Tr.in("en_us", () -> Tr.reword(promoted)), "and for the next reader");
        assertEquals("Tura s-a încheiat.", Tr.in("ro_ro", () -> Tr.reword(Tr.in("en_us", () -> Tr.t("Shift over.")))));
        assertEquals("Shift over", Tr.in("ro_ro", () -> Tr.reword("Shift over")), "a player's own words");
        assertEquals(null, Tr.reword(null));
    }

    @Test
    void aMessageThatIsItsOwnArgumentStillEnds() {
        Tr.use("en_us", Map.of("ro_ro", Map.of("Trainee", "Stagiar")), Map.of());
        String same = Tr.t("%s", "Trainee");
        assertEquals("Trainee", Tr.in("ro_ro", () -> Tr.reword(same)));
    }

    /** One player's screen is in that player's language; everyone else keeps the server's. */
    @Test
    void aScreenIsBuiltInThePlayersLanguage() throws IOException {
        Path lang = Files.createDirectories(configDir.resolve("straja/lang"));
        Files.writeString(lang.resolve("es_es.json"), "{\"Trainee\": \"Recluta\"}");
        StrajaLanguage.activate("en_us", configDir);
        assertEquals("Stagiar", Tr.in("ro_ro", () -> Tr.t("Trainee")));
        assertEquals("Stagiar", Tr.in("ro_ro", () -> Tr.data("Trainee")));
        assertEquals("Recluta", Tr.in("es_mx", () -> Tr.t("Trainee")), "a regional variant uses its family");
        assertEquals("Trainee", Tr.in("ja_jp", () -> Tr.t("Trainee")), "no such translation");
        assertEquals("Trainee", Tr.in(null, () -> Tr.t("Trainee")));
        assertEquals("Trainee Stagiar", Tr.in("en_us", () ->
                Tr.t("Trainee") + " " + Tr.in("ro_ro", () -> Tr.t("Trainee"))));
        assertEquals("Trainee", Tr.t("Trainee"));

        StrajaLanguage.activate("ro_ro", configDir);
        assertEquals("Trainee", Tr.in("en_us", () -> Tr.t("Trainee")));
        assertEquals("Trainee", Tr.in("en_gb", () -> Tr.t("Trainee")));
        assertEquals("Stagiar", Tr.in("ja_jp", () -> Tr.t("Trainee")), "the server's language");
    }

    @Test
    void ownerFileRewordsMessagesAndAddsLanguages() throws IOException {
        Path lang = Files.createDirectories(configDir.resolve("straja/lang"));
        Files.writeString(lang.resolve("de_de.json"), "{\"Trainee\": \"Rekrut\"}");
        StrajaLanguage.activate("de_de", configDir);
        assertEquals("Rekrut", Tr.t("Trainee"));
        assertEquals("Guard", Tr.t("Guard"));

        Files.writeString(lang.resolve("en_us.json"), "{\"Guard\": \"Officer\"}");
        StrajaLanguage.activate("en_us", configDir);
        assertEquals("Officer", Tr.t("Guard"));

        Files.writeString(lang.resolve("en_us.json"), "{ not json");
        StrajaLanguage.activate("en_us", configDir);
        assertEquals("Guard", Tr.t("Guard"));
    }

    /** Every English message in the code: the arguments of Tr.t and Tr.n. */
    private static TreeSet<String> messages() throws IOException {
        var messages = new TreeSet<String>();
        for (Path file : sources()) {
            Matcher marked = MARKED.matcher(Files.readString(file));
            while (marked.find()) messages.add(unquote(marked.group(1)));
        }
        return messages;
    }

    /** The names, quiz lines and job lines of the default config. */
    private static List<String> shippedPolicyTexts() {
        var texts = new ArrayList<String>();
        new StrajaPolicies().mapTexts(text -> {
            texts.add(text);
            return text;
        });
        return texts;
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
