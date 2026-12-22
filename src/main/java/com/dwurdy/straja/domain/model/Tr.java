package com.dwurdy.straja.domain.model;

import java.util.HashMap;
import java.util.Map;

/**
 * Server-side text in the server's language, gettext style: the Romanian
 * source text is the message id and a catalog maps it to the active language.
 * A message without a catalog entry shows its source text, so a missing
 * translation is visible but never breaks a flow.
 *
 * <p>Messages sent with a translation key ({@code tellKey}, {@code refuse})
 * follow each client's language instead and do not pass through here.
 */
public final class Tr {
    /** The language the message ids are written in. */
    public static final String SOURCE_LANGUAGE = "ro_ro";

    private record Active(String language, Map<String, String> fromSource,
                          Map<String, String> toSource) {}

    private static final Active SOURCE = new Active(SOURCE_LANGUAGE, Map.of(), Map.of());

    private static volatile Active active = SOURCE;

    private Tr() {}

    /**
     * Activates a language. {@code catalog} maps source text to that language
     * and is empty for the source language. {@code english} is the English
     * catalog, kept to translate English config defaults back to the source
     * language (see {@link #data}).
     */
    public static void use(String language, Map<String, String> catalog,
                           Map<String, String> english) {
        Map<String, String> reversed = new HashMap<>();
        english.forEach((source, text) -> reversed.putIfAbsent(text, source));
        active = new Active(language, Map.copyOf(catalog), Map.copyOf(reversed));
    }

    /** Back to the source language, as in a runtime without a catalog. */
    public static void reset() {
        active = SOURCE;
    }

    public static String language() {
        return active.language();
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
        String text = active.fromSource().getOrDefault(source, source);
        return args == null || args.length == 0 ? text : fill(text, args);
    }

    /**
     * Translates text that came from the config: English and Romanian
     * defaults both show in the active language, custom text stays as is.
     */
    public static String data(String configured) {
        if (configured == null) return null;
        Active now = active;
        String source = now.toSource().getOrDefault(configured, configured);
        return now.fromSource().getOrDefault(source, source);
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
