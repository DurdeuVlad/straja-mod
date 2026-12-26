package com.dwurdy.straja.config;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Builds {@link StrajaServerConfig}. Every setting must explain itself: a
 * definition without a comment stops the build of the spec, and the default of
 * a switch or a text is added to its comment (NeoForge does that for numbers).
 */
final class SettingsBuilder {
    private final ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
    private final Set<String> afterRestart = new HashSet<>();
    private final Set<String> fileOnly = new HashSet<>();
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
        builder.comment(lines);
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

    /** Settings from {@link #fileOnly}, as {@code section.key}. */
    Set<String> settingsFileOnly() {
        return Set.copyOf(fileOnly);
    }

    ModConfigSpec.BooleanValue define(String key, boolean value) {
        explain(key, value);
        return builder.define(key, value);
    }

    ModConfigSpec.ConfigValue<String> define(String key, String value) {
        explain(key, "\"" + value + "\"");
        return builder.define(key, value);
    }

    ModConfigSpec.ConfigValue<String> define(String key, String value, Predicate<Object> valid) {
        explain(key, "\"" + value + "\"");
        return builder.define(key, value, valid);
    }

    ModConfigSpec.IntValue defineInRange(String key, int value, int min, int max) {
        checkExplained(key);
        return builder.defineInRange(key, value, min, max);
    }

    ModConfigSpec.DoubleValue defineInRange(String key, double value, double min, double max) {
        checkExplained(key);
        return builder.defineInRange(key, value, min, max);
    }

    <T> ModConfigSpec.ConfigValue<List<? extends T>> defineListAllowEmpty(
            List<String> key, List<? extends T> value, Supplier<T> newElement, Predicate<Object> valid) {
        checkExplained(key.toString());
        return builder.defineListAllowEmpty(key, value, newElement, valid);
    }

    ModConfigSpec build() {
        return builder.build();
    }

    private void explain(String key, Object value) {
        checkExplained(key);
        builder.comment("Default: " + value);
    }

    private void checkExplained(String key) {
        if (!explained) throw new IllegalStateException("Setting without a comment: " + key);
        explained = false;
        if (special != null) special.add(section + "." + key);
        special = null;
    }
}
