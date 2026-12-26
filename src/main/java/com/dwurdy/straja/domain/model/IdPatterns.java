package com.dwurdy.straja.domain.model;

import java.util.Collection;
import java.util.Map;
import java.util.function.BiPredicate;

/**
 * Matches an item, block or entity id against a list from the config. An entry
 * is an id, {@code #tag}, {@code modid:*} for everything of one mod, or
 * {@code *} for everything.
 */
public final class IdPatterns {
    private static volatile BiPredicate<String, String> tags = (tag, id) -> false;

    private IdPatterns() {}

    /** {@code lookup} answers whether an id (second argument) is in a tag (first, without #). */
    public static void useTags(BiPredicate<String, String> lookup) {
        tags = lookup;
    }

    public static boolean matches(Collection<String> entries, String id) {
        if (entries == null || id == null || entries.isEmpty()) return false;
        if (entries.contains(id)) return true;
        for (String entry : entries) if (isPattern(entry) && matches(entry, id)) return true;
        return false;
    }

    /** The value of the first matching entry; an exact id wins over a pattern. */
    public static int value(Map<String, Integer> entries, String id, int otherwise) {
        if (entries == null || id == null) return otherwise;
        Integer exact = entries.get(id);
        if (exact != null) return exact;
        for (var entry : entries.entrySet()) {
            if (isPattern(entry.getKey()) && matches(entry.getKey(), id)) return entry.getValue();
        }
        return otherwise;
    }

    public static boolean isPattern(String entry) {
        return entry != null && (entry.startsWith("#") || entry.endsWith("*"));
    }

    private static boolean matches(String entry, String id) {
        return entry.startsWith("#") ? tags.test(entry.substring(1), id)
                : id.startsWith(entry.substring(0, entry.length() - 1));
    }
}
