package com.dwurdy.straja.config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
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
    private boolean explained;

    void push(String section) {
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
    }
}
