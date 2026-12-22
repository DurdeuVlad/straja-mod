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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Loads the text the server writes. English is the source text in the code;
 * every other shipped language is one file, {@code data/straja/text/<language>.json},
 * that maps the English text of a message to its translation. A server owner's
 * {@code config/straja/lang/<language>.json} has the same form: it rewords a
 * shipped language or adds a new one. Every message a file leaves out stays in
 * English.
 */
public final class StrajaLanguage {
    public static final String ENGLISH = Tr.SOURCE_LANGUAGE;
    /** Shipped translations. A new one is its file plus its code here. */
    public static final List<String> TRANSLATIONS = List.of("ro_ro");
    /** Shipped wordings that changed since: configs and worlds may still hold them. */
    private static final Map<String, String> FORMER_WORDINGS = Map.of("Comisaru'", "Commissioner");
    private static final String CODE = "[A-Za-z]{2,3}[_-][A-Za-z]{2,4}";
    private static final Logger LOGGER = LoggerFactory.getLogger("Straja");
    private static final Map<String, Map<String, String>> SHIPPED = loadShipped();

    private StrajaLanguage() {}

    /** English text to its translation, in catalog order. */
    public static Map<String, String> shipped(String language) {
        return SHIPPED.getOrDefault(language, Map.of());
    }

    /** Every wording Straja ships for an English text, the English one first. */
    public static Set<String> wordings(String english) {
        Set<String> all = new LinkedHashSet<>();
        all.add(english);
        SHIPPED.values().forEach(catalog -> {
            if (catalog.containsKey(english)) all.add(catalog.get(english));
        });
        return all;
    }

    /** Activates a language, with the server owner's own wording from {@code configDir}. */
    public static void activate(String configured, Path configDir) {
        Map<String, Map<String, String>> catalogs = new HashMap<>();
        SHIPPED.forEach((language, catalog) -> catalogs.put(language, new HashMap<>(catalog)));
        Path dir = configDir.resolve("straja").resolve("lang");
        readCustom(dir).forEach((language, custom) ->
                catalogs.computeIfAbsent(language, added -> new HashMap<>()).putAll(custom));

        Map<String, String> toSource = new HashMap<>(FORMER_WORDINGS);
        SHIPPED.values().forEach(catalog ->
                catalog.forEach((english, text) -> toSource.putIfAbsent(text, english)));
        catalogs.values().forEach(catalog ->
                catalog.forEach((english, text) -> toSource.putIfAbsent(text, english)));

        String language = normalize(configured);
        if (!ENGLISH.equals(language) && !catalogs.containsKey(language)) {
            LOGGER.warn(Text.STRAJA_PREFIX + "No text for language '{}': expected {}. Showing English.",
                    language, dir.resolve(language + ".json"));
        }
        Tr.use(language, catalogs, toSource);
    }

    private static String normalize(String configured) {
        String language = configured == null ? "" : configured.trim().toLowerCase(Locale.ROOT)
                .replace('-', '_');
        return isLanguageCode(language) ? language : ENGLISH;
    }

    static boolean isLanguageCode(Object value) {
        return value instanceof String s && s.matches(CODE);
    }

    private static Map<String, Map<String, String>> loadShipped() {
        Map<String, Map<String, String>> all = new LinkedHashMap<>();
        for (String language : TRANSLATIONS) {
            String resource = "/data/straja/text/" + language + ".json";
            try (InputStream stream = StrajaLanguage.class.getResourceAsStream(resource)) {
                if (stream == null) throw new IllegalStateException("Missing " + resource);
                all.put(language, parse(new InputStreamReader(stream, StandardCharsets.UTF_8)));
            } catch (IOException e) {
                throw new IllegalStateException("Unreadable " + resource, e);
            }
        }
        return all;
    }

    /** The owner's language files, by language code. */
    private static Map<String, Map<String, String>> readCustom(Path dir) {
        Map<String, Map<String, String>> all = new HashMap<>();
        if (!Files.isDirectory(dir)) return all;
        try (var files = Files.newDirectoryStream(dir, "*.json")) {
            for (Path file : files) {
                String name = file.getFileName().toString().replaceFirst("\\.json$", "");
                if (!isLanguageCode(name)) continue;
                try (Reader reader = Files.newBufferedReader(file)) {
                    Map<String, String> custom = new HashMap<>();
                    // Up to 1.1.2 the English text quoted with « ».
                    parse(reader).forEach((english, text) ->
                            custom.put(english.replaceAll("«([^»]*)»", "\"$1\""), text));
                    all.put(normalize(name), custom);
                } catch (IOException | JsonParseException e) {
                    LOGGER.error(Text.STRAJA_PREFIX + "Ignoring unreadable language file {}", file, e);
                }
            }
        } catch (IOException e) {
            LOGGER.error(Text.STRAJA_PREFIX + "Cannot list the language files in {}", dir, e);
        }
        return all;
    }

    private static Map<String, String> parse(Reader reader) {
        Map<String, String> parsed = new Gson().fromJson(reader,
                new TypeToken<LinkedHashMap<String, String>>() {}.getType());
        if (parsed == null) return Map.of();
        parsed.values().removeIf(java.util.Objects::isNull);
        return parsed;
    }
}
