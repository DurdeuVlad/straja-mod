package com.dwurdy.straja.config;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Builds {@link StrajaServerConfig}. Every setting must explain itself: a
 * definition without a comment stops the build of the spec, and the default of
 * a switch, a text or a number is added to its comment. Forge keeps only the
 * last comment it is given, so the lines are collected here.
 */
public final class SettingsBuilder {
    /** Lowest and highest number a setting takes; Forge keeps its own record of that private. */
    public record Limits(Number min, Number max) {}

    private final ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
    private final Set<String> afterRestart = new HashSet<>();
    private final Set<String> fileOnly = new HashSet<>();
    private final Map<String, Limits> limits = new HashMap<>();
    private final List<String> lines = new ArrayList<>();
    private Set<String> special;
    private String section = "";
    private boolean explained;

    void push(String section) {
        this.section = section;
        builder.push(section);
    }

    void pop() {
        builder.pop();
    }

    /** Explains a whole section; the next call must be {@link #push}. */
    SettingsBuilder sectionComment(String... lines) {
        builder.comment(lines);
        return this;
    }

    SettingsBuilder comment(String... lines) {
        this.lines.addAll(List.of(lines));
        explained = true;
        return this;
    }

    /** The next setting is read once when the server starts. */
    SettingsBuilder afterRestart(String... lines) {
        special = afterRestart;
        return comment(lines).comment("Applies after a server restart.");
    }

    /** The next setting decides who controls the server: no command changes it. */
    SettingsBuilder fileOnly(String... lines) {
        special = fileOnly;
        return comment(lines).comment("Changes only in this file, and applies after a server restart.");
    }

    /** Settings from {@link #afterRestart}, as {@code section.key}. */
    Set<String> settingsAfterRestart() {
        return Set.copyOf(afterRestart);
    }

    Map<String, Limits> limits() {
        return Map.copyOf(limits);
    }

    /** Settings from {@link #fileOnly}, as {@code section.key}. */
    Set<String> settingsFileOnly() {
        return Set.copyOf(fileOnly);
    }

    ForgeConfigSpec.BooleanValue define(String key, boolean value) {
        explain(key, value);
        return builder.define(key, value);
    }

    ForgeConfigSpec.ConfigValue<String> define(String key, String value) {
        explain(key, "\"" + value + "\"");
        return builder.define(key, value);
    }

    ForgeConfigSpec.ConfigValue<String> define(String key, String value, Predicate<Object> valid) {
        explain(key, "\"" + value + "\"");
        return builder.define(key, value, valid);
    }

    ForgeConfigSpec.IntValue defineInRange(String key, int value, int min, int max) {
        explain(key, value);
        limits.put(section + "." + key, new Limits(min, max));
        return builder.defineInRange(key, value, min, max);
    }

    ForgeConfigSpec.DoubleValue defineInRange(String key, double value, double min, double max) {
        explain(key, value);
        limits.put(section + "." + key, new Limits(min, max));
        return builder.defineInRange(key, value, min, max);
    }

    <T> ForgeConfigSpec.ConfigValue<List<? extends T>> defineListAllowEmpty(
            List<String> key, List<? extends T> value, Supplier<T> newElement, Predicate<Object> valid) {
        return defineListAllowEmpty(key, value, valid);
    }

    <T> ForgeConfigSpec.ConfigValue<List<? extends T>> defineListAllowEmpty(
            List<String> key, List<? extends T> value, Predicate<Object> valid) {
        checkExplained(key.get(0));
        writeComment();
        return builder.defineListAllowEmpty(key, () -> value, valid);
    }

    ForgeConfigSpec build() {
        return builder.build();
    }

    private void explain(String key, Object value) {
        checkExplained(key);
        lines.add("Default: " + value);
        writeComment();
    }

    private void writeComment() {
        builder.comment(lines.toArray(String[]::new));
        lines.clear();
    }

    private void checkExplained(String key) {
        if (!explained) throw new IllegalStateException("Setting without a comment: " + key);
        explained = false;
        if (special != null) special.add(section + "." + key);
        special = null;
    }
}
