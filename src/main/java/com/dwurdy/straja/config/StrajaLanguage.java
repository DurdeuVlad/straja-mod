package com.dwurdy.straja.config;

import com.dwurdy.straja.domain.model.Text;
import com.dwurdy.straja.domain.model.Tr;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Loads the server-side text for the configured language. English and Romanian
 * ship in the jar. A file {@code config/straja/lang/<language>.json} rewords
 * messages or adds a language: it maps the English text of a message to the
 * text to show, and every message it leaves out stays in English.
 */
public final class StrajaLanguage {
    public static final String ENGLISH = "en_us";
    private static final String CATALOG = "/data/straja/text/en_us.json";
    private static final Logger LOGGER = LoggerFactory.getLogger("Straja");
    private static final Map<String, String> ENGLISH_CATALOG = loadCatalog();

    private StrajaLanguage() {}

    /** Romanian source text to English, in catalog order. */
    public static Map<String, String> english() {
        return ENGLISH_CATALOG;
    }

    /** Activates a language, with the server owner's own wording from {@code configDir}. */
    public static void activate(String configured, Path configDir) {
        String language = normalize(configured);
        Path file = configDir.resolve("straja").resolve("lang").resolve(language + ".json");
        Map<String, String> custom = readCustom(file);
        boolean source = Tr.SOURCE_LANGUAGE.equals(language);
        if (custom.isEmpty() && !source && !ENGLISH.equals(language)) {
            LOGGER.warn(Text.STRAJA_PREFIX + "No text for language '{}': expected {}. Showing English.",
                    language, file);
        }
        Map<String, String> catalog = source ? new HashMap<>() : new HashMap<>(ENGLISH_CATALOG);
        if (!custom.isEmpty()) {
            ENGLISH_CATALOG.forEach((message, english) -> {
                String text = custom.get(english);
                if (text != null) catalog.put(message, text);
            });
        }
        Tr.use(language, catalog, ENGLISH_CATALOG);
    }

    private static String normalize(String configured) {
        String language = configured == null ? "" : configured.trim().toLowerCase(Locale.ROOT)
                .replace('-', '_');
        return isLanguageCode(language) ? language : ENGLISH;
    }

    static boolean isLanguageCode(Object value) {
        return value instanceof String s && s.matches("[A-Za-z]{2,3}[_-][A-Za-z]{2,4}");
    }

    private static Map<String, String> loadCatalog() {
        try (InputStream stream = StrajaLanguage.class.getResourceAsStream(CATALOG)) {
            if (stream == null) throw new IllegalStateException("Missing " + CATALOG);
            return parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException("Unreadable " + CATALOG, e);
        }
    }

    private static Map<String, String> readCustom(Path file) {
        if (!Files.isRegularFile(file)) return Map.of();
        try (Reader reader = Files.newBufferedReader(file)) {
            return parse(reader);
        } catch (IOException | JsonParseException e) {
            LOGGER.error(Text.STRAJA_PREFIX + "Ignoring unreadable language file {}", file, e);
            return Map.of();
        }
    }

    private static Map<String, String> parse(Reader reader) {
        Map<String, String> parsed = new Gson().fromJson(reader,
                new TypeToken<LinkedHashMap<String, String>>() {}.getType());
        if (parsed == null) return Map.of();
        parsed.values().removeIf(java.util.Objects::isNull);
        return parsed;
    }
}
