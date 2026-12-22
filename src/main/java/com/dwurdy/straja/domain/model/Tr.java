package com.dwurdy.straja.domain.model;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Text the server writes, gettext style: the English source text is the
 * message id and a catalog maps it to another language. A message without a
 * catalog entry shows its English text, so a missing translation never breaks
 * a flow.
 *
 * <p>Books and records use the server's language. A screen that only one
 * player sees is built inside {@link #in}, which picks that player's language.
 * Chat is written once and may go to several players, so each delivery says it
 * again in the reader's language with {@link #reword}.
 * Messages sent with a translation key ({@code tellKey}, {@code refuse})
 * follow each client's language and do not pass through here.
 */
public final class Tr {
    /** The language the message ids are written in. */
    public static final String SOURCE_LANGUAGE = "en_us";

    private record Active(String language, Map<String, Map<String, String>> catalogs,
                          Map<String, String> toSource) {
        Map<String, String> catalog(String wanted) {
            return catalogs.getOrDefault(wanted, Map.of());
        }
    }

    private static final Active SOURCE = new Active(SOURCE_LANGUAGE,
            Map.of(SOURCE_LANGUAGE, Map.of()), Map.of());

    private static volatile Active active = SOURCE;
    /** The language of the one player whose screen this thread is building. */
    private static final ThreadLocal<String> viewer = new ThreadLocal<>();

    /** How many recent messages a thread can still {@link #reword}. */
    private static final int REMEMBERED = 256;

    private record Said(String source, String[] args) {}

    /** What this thread wrote lately, by the text that came out. */
    private static final ThreadLocal<Map<String, Said>> recent = ThreadLocal.withInitial(() ->
            new LinkedHashMap<>() {
                @Override protected boolean removeEldestEntry(Map.Entry<String, Said> eldest) {
                    return size() > REMEMBERED;
                }
            });

    private Tr() {}

    /**
     * Activates the server's language. {@code catalogs} holds every available
     * language, each as source text to translated text. {@code toSource} maps
     * translated text back to its source text, for values saved in another
     * language (see {@link #data}).
     */
    public static void use(String language, Map<String, Map<String, String>> catalogs,
                           Map<String, String> toSource) {
        Map<String, Map<String, String>> all = new HashMap<>();
        all.put(SOURCE_LANGUAGE, Map.of());
        catalogs.forEach((code, catalog) -> all.put(code, Map.copyOf(catalog)));
        active = new Active(language, Map.copyOf(all), Map.copyOf(toSource));
    }

    /** Back to the source language, as in a runtime without a catalog. */
    public static void reset() {
        active = SOURCE;
    }

    /** The language {@link #t} writes in right now. */
    public static String language() {
        String own = viewer.get();
        return own == null ? active.language() : own;
    }

    /**
     * Runs {@code build} in a player's own language. A regional variant falls
     * back to the available one, such as es_mx to es_es; a language Straja
     * does not have leaves the server's language in place.
     */
    public static <T> T in(String language, Supplier<T> build) {
        String before = viewer.get();
        viewer.set(match(language));
        try {
            return build.get();
        } finally {
            if (before == null) viewer.remove();
            else viewer.set(before);
        }
    }

    /** The available language closest to {@code wanted}, or null. */
    public static String match(String wanted) {
        if (wanted == null) return null;
        String code = wanted.toLowerCase(Locale.ROOT);
        var available = active.catalogs().keySet();
        if (available.contains(code)) return code;
        String family = code.split("_", 2)[0] + "_";
        return available.stream().filter(other -> other.startsWith(family)).sorted().findFirst().orElse(null);
    }

    /**
     * Marks text that is stored in a constant. Constants initialize before
     * the language is known, so the reader passes them through {@link #t}.
     */
    public static String n(String source) {
        return source;
    }

    /**
     * Translates {@code source} and fills its placeholders: {@code %s} takes
     * the next argument, {@code %2$s} a numbered one. Any other percent sign
     * is plain text.
     */
    public static String t(String source, Object... args) {
        if (source == null) return null;
        String text = active.catalog(language()).getOrDefault(source, source);
        String said = args == null || args.length == 0 ? text : fill(text, args);
        var memory = recent.get();
        memory.remove(said);
        memory.put(said, new Said(source, asText(args)));
        return said;
    }

    /** Text only, so that remembering a message never keeps a player or an item alive. */
    private static String[] asText(Object[] args) {
        if (args == null) return null;
        String[] parts = new String[args.length];
        for (int i = 0; i < parts.length; i++) parts[i] = String.valueOf(args[i]);
        return parts;
    }

    /**
     * Says a message again in the current language, with the arguments it had.
     * Only a whole message that {@link #t} wrote on this thread a moment ago is
     * known; any other text, such as a name or a player's own words, comes back
     * unchanged.
     */
    public static String reword(String text) {
        Said said = text == null ? null : recent.get().get(text);
        if (said == null) return text;
        if (said.args() == null) return t(said.source());
        Object[] args = new Object[said.args().length];
        System.arraycopy(said.args(), 0, args, 0, args.length);
        for (int i = 0; i < args.length; i++) {
            // An argument equal to the message itself would never end.
            if (!text.equals(args[i])) args[i] = reword((String) args[i]);
        }
        return t(said.source(), args);
    }

    /**
     * Translates text that came from the config or a saved world: shipped text
     * in any available language shows in the active one, custom text stays as
     * is.
     */
    public static String data(String stored) {
        if (stored == null) return null;
        return t(active.toSource().getOrDefault(stored, stored));
    }

    /** {@code stored} and its wording in every available language. */
    public static Set<String> wordings(String stored) {
        String source = active.toSource().getOrDefault(stored, stored);
        Set<String> all = new LinkedHashSet<>(List.of(stored, source));
        active.catalogs().values().forEach(catalog -> {
            if (catalog.containsKey(source)) all.add(catalog.get(source));
        });
        return all;
    }

    private static String fill(String text, Object[] args) {
        StringBuilder out = new StringBuilder(text.length() + 16 * args.length);
        int next = 0;
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '%' && i + 1 < text.length()) {
                if (text.charAt(i + 1) == 's' && next < args.length) {
                    out.append(args[next++]);
                    i += 2;
                    continue;
                }
                if (i + 3 < text.length() && Character.isDigit(text.charAt(i + 1))
                        && text.charAt(i + 2) == '$' && text.charAt(i + 3) == 's') {
                    int index = text.charAt(i + 1) - '1';
                    if (index >= 0 && index < args.length) {
                        out.append(args[index]);
                        i += 4;
                        continue;
                    }
                }
            }
            out.append(c);
            i++;
        }
        return out.toString();
    }
}
