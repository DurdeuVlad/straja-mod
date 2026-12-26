package com.dwurdy.straja.config;

import com.dwurdy.straja.domain.model.IdPatterns;
import com.dwurdy.straja.domain.model.SettingText;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Every setting of {@code straja-server.toml} by its {@code section.key} name.
 * The list is read from the config spec itself, so the file and
 * {@code /straja config} can never disagree about what exists.
 */
public final class StrajaSettings {
    /** Left in the file only to be moved away; it may hold a secret, so it is never shown. */
    private static final Set<String> HIDDEN = Set.of("outbound.discordWebhookUrl");

    /** Lists of items and blocks, checked for ids that no installed mod has. */
    private static final List<String> ID_LISTS = List.of("artifactRegistry.regulatedItemIds", "mask.itemIds",
            "storage.watchedItems", "rooms.allowedAccessBlocks", "escape.tunnelBlocks", "escape.contrabandItems");

    private static final Map<String, Setting> ALL = new LinkedHashMap<>();

    static {
        collect(StrajaServerConfig.SPEC.getValues());
    }

    private StrajaSettings() {}

    /** One line of the config file. */
    public static final class Setting {
        private final String path;
        private final ForgeConfigSpec.ConfigValue<Object> value;
        private final ForgeConfigSpec.ValueSpec spec;

        @SuppressWarnings("unchecked")
        private Setting(ForgeConfigSpec.ConfigValue<?> value) {
            this.path = String.join(".", value.getPath());
            this.value = (ForgeConfigSpec.ConfigValue<Object>) value;
            this.spec = StrajaServerConfig.SPEC.getSpec().get(value.getPath());
        }

        public String path() {
            return path;
        }

        public String section() {
            return path.substring(0, path.indexOf('.'));
        }

        public String comment() {
            return spec.getComment() == null ? "" : spec.getComment();
        }

        public Object get() {
            return value.get();
        }

        public Object defaultValue() {
            return spec.getDefault();
        }

        public boolean isList() {
            return defaultValue() instanceof List<?>;
        }

        public boolean isChanged() {
            // Older versions wrote these lists in a random order.
            if (ID_LISTS.contains(path) && get() instanceof List<?> now && defaultValue() instanceof List<?> before) {
                return !Set.copyOf(now).equals(Set.copyOf(before));
            }
            return !SettingText.same(get(), defaultValue());
        }

        /** No command changes who controls the server, only somebody with access to its files. */
        public boolean isFileOnly() {
            return StrajaServerConfig.FILE_ONLY.contains(path);
        }

        public boolean needsRestart() {
            return isFileOnly() || StrajaServerConfig.AFTER_RESTART.contains(path);
        }

        /** Lowest and highest number the setting takes, or null when there is no limit. */
        public SettingsBuilder.Limits range() {
            return StrajaServerConfig.LIMITS.get(path);
        }

        public boolean accepts(Object candidate) {
            return spec.test(candidate);
        }

        /** The first entry of {@code list} that this setting does not take, or null. */
        public Object firstBadEntry(List<?> list) {
            if (!isList()) return null;
            return list.stream().filter(entry -> !spec.test(List.of(entry))).findFirst().orElse(null);
        }
    }

    public static Collection<Setting> all() {
        return ALL.values();
    }

    /** Finds a setting without regard to upper and lower case; null when there is none. */
    public static Setting find(String path) {
        Setting exact = ALL.get(path);
        if (exact != null) return exact;
        return ALL.values().stream().filter(setting -> setting.path().equalsIgnoreCase(path))
                .findFirst().orElse(null);
    }

    /** Section names in the order of the file, each with its settings. */
    public static Map<String, List<Setting>> bySection() {
        return ALL.values().stream()
                .collect(Collectors.groupingBy(Setting::section, LinkedHashMap::new, Collectors.toList()));
    }

    /** Settings whose name or explanation holds every word of {@code text}. */
    public static List<Setting> search(String text) {
        String[] words = text.toLowerCase(Locale.ROOT).trim().split("\\s+");
        return ALL.values().stream().filter(setting -> {
            String haystack = (setting.path() + " " + setting.comment()).toLowerCase(Locale.ROOT);
            for (String word : words) if (!haystack.contains(word)) return false;
            return true;
        }).toList();
    }

    /** Writes the values into the file in one go. The caller has checked them. */
    public static void write(Map<Setting, Object> values) {
        Map<ForgeConfigSpec.ConfigValue<Object>, Object> changed = new LinkedHashMap<>();
        values.forEach((setting, value) -> changed.put(setting.value, value));
        StrajaServerConfig.write(changed);
    }

    /** Ids in item and block lists that {@code exists} does not know, as {@code setting: id}. */
    public static List<String> unknownIds(java.util.function.Predicate<String> exists) {
        List<String> unknown = new ArrayList<>();
        for (String path : ID_LISTS) {
            for (Object entry : (List<?>) ALL.get(path).get()) {
                String id = String.valueOf(entry).split("=", 2)[0].trim();
                if (!id.isEmpty() && !IdPatterns.isPattern(id) && !exists.test(id)) unknown.add(path + ": " + id);
            }
        }
        return unknown;
    }

    private static void collect(UnmodifiableConfig values) {
        for (Object value : values.valueMap().values()) {
            if (value instanceof ForgeConfigSpec.ConfigValue<?> single) {
                Setting setting = new Setting(single);
                if (!HIDDEN.contains(setting.path())) ALL.put(setting.path(), setting);
            } else if (value instanceof UnmodifiableConfig section) {
                collect(section);
            }
        }
    }
}
