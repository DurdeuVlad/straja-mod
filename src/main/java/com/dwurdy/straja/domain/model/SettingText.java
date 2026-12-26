package com.dwurdy.straja.domain.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * How a setting is written in a command: {@code true}, {@code 5}, plain text,
 * or list entries separated by {@code ;}. {@code []} is an empty list and
 * {@code ""} an empty text.
 */
public final class SettingText {
    private static final String EMPTY_LIST = "[]";
    private static final String EMPTY_TEXT = "\"\"";
    private static final Pattern SEPARATOR = Pattern.compile(";");
    /** Exam entries hold ";" between their answers; a new entry starts with "id|rank|". */
    private static final Pattern EXAM_SEPARATOR = Pattern.compile(";(?=[^|;]+\\|\\d+\\|)");

    private SettingText() {}

    public static String write(Object value) {
        if (value instanceof List<?> list) {
            if (list.isEmpty()) return EMPTY_LIST;
            var text = new StringBuilder();
            for (Object entry : list) text.append(text.isEmpty() ? "" : "; ").append(entry);
            return text.toString();
        }
        String text = String.valueOf(value);
        return text.isEmpty() ? EMPTY_TEXT : text;
    }

    /**
     * Reads {@code raw} as the kind of value {@code example} is.
     *
     * @throws NumberFormatException when a number was expected
     * @throws IllegalArgumentException when true or false was expected
     */
    public static Object read(String raw, Object example) {
        String text = raw.trim();
        if (example instanceof Boolean) {
            if (text.equalsIgnoreCase("true") || text.equalsIgnoreCase("on")) return true;
            if (text.equalsIgnoreCase("false") || text.equalsIgnoreCase("off")) return false;
            throw new IllegalArgumentException(text);
        }
        if (example instanceof Integer) return Integer.valueOf(text);
        if (example instanceof Double) {
            double number = Double.parseDouble(text);
            if (!Double.isFinite(number)) throw new NumberFormatException(text);
            return number;
        }
        if (example instanceof List<?> list) return entries(text, list);
        return text.length() >= 2 && text.startsWith("\"") && text.endsWith("\"")
                ? text.substring(1, text.length() - 1) : text;
    }

    private static List<Object> entries(String text, List<?> example) {
        List<Object> entries = new ArrayList<>();
        if (text.equals(EMPTY_LIST)) return entries;
        boolean exam = example.stream().anyMatch(entry -> String.valueOf(entry).contains(";"));
        for (String part : (exam ? EXAM_SEPARATOR : SEPARATOR).split(text)) {
            if (!part.isBlank()) entries.add(entry(part, example));
        }
        return entries;
    }

    /** One list entry, as a number when the list holds numbers. */
    public static Object entry(String text, List<?> example) {
        return !example.isEmpty() && example.get(0) instanceof Integer
                ? (Object) Integer.valueOf(text.trim()) : text.trim();
    }

    /** Equal, where the order of {@code key=value} entries does not matter. */
    public static boolean same(Object left, Object right) {
        if (!(left instanceof List<?> one) || !(right instanceof List<?> other)) return left.equals(right);
        if (isMap(one) && isMap(other)) return one.size() == other.size() && new HashSet<>(one).equals(new HashSet<>(other));
        return one.equals(other);
    }

    /**
     * Adds an entry. In a list of {@code key=value} pairs with one value per
     * key, an entry with the same key is replaced.
     */
    public static List<Object> with(List<?> list, Object entry, List<?> example) {
        List<Object> result = new ArrayList<>(list);
        int same = isMap(list) && hasUniqueKeys(example) && hasUniqueKeys(list) ? indexOfKey(list, key(entry)) : -1;
        if (same >= 0) result.set(same, entry);
        else if (!result.contains(entry)) result.add(entry);
        return result;
    }

    /** Removes an entry by its whole text or, for {@code key=value} pairs, by its key; null when absent. */
    public static List<Object> without(List<?> list, String entry) {
        String wanted = entry.trim();
        List<Object> result = new ArrayList<>(list);
        boolean removed = result.removeIf(present -> String.valueOf(present).equals(wanted));
        if (!removed && isMap(list)) removed = result.removeIf(present -> key(present).equals(wanted));
        return removed ? result : null;
    }

    private static boolean isMap(List<?> list) {
        return !list.isEmpty() && list.stream().allMatch(entry -> String.valueOf(entry).indexOf('=') > 0);
    }

    private static boolean hasUniqueKeys(List<?> list) {
        Set<String> keys = new HashSet<>();
        return list.stream().allMatch(entry -> keys.add(key(entry)));
    }

    private static int indexOfKey(List<?> list, String key) {
        for (int i = 0; i < list.size(); i++) if (key(list.get(i)).equals(key)) return i;
        return -1;
    }

    private static String key(Object entry) {
        String text = String.valueOf(entry);
        int separator = text.indexOf('=');
        return separator < 0 ? text : text.substring(0, separator).trim();
    }
}
