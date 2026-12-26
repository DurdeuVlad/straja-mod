package com.dwurdy.straja.config;

import com.dwurdy.straja.config.StrajaSettings.Setting;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Named groups of settings that an admin applies in one go. Straja ships two;
 * a server or a modpack adds its own as {@code config/straja/presets/<name>.json}:
 * {@code {"description": "...", "settings": {"quiz.enabled": false}}}.
 * A preset changes only the settings it names and is never applied by itself.
 */
public final class SettingPresets {
    /** Everything at its default, which is the full roleplay game. */
    public static final String FULL_ROLEPLAY = "full-roleplay";
    public static final String SIMPLE_JAIL = "simple-jail";
    /** What the last applied preset replaced. */
    public static final String PREVIOUS = "previous";

    private static final Pattern NAME = Pattern.compile("[a-z0-9_-]{1,40}");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    /** {@code problems} names every line that cannot be used; such a preset is not applied. */
    public record Preset(String name, String description, Map<Setting, Object> settings, List<String> problems) {}

    private final Path folder;

    public SettingPresets(Path folder) {
        this.folder = folder;
    }

    public static boolean isName(String name) {
        return NAME.matcher(name).matches();
    }

    /** The names a server may not give to its own presets. */
    public static boolean isBuiltIn(String name) {
        return name.equals(FULL_ROLEPLAY) || name.equals(SIMPLE_JAIL);
    }

    public List<String> names() {
        var names = new ArrayList<>(List.of(SIMPLE_JAIL, FULL_ROLEPLAY));
        if (Files.isDirectory(folder)) {
            try (var files = Files.list(folder)) {
                var own = new TreeSet<String>();
                files.map(file -> file.getFileName().toString())
                        .filter(file -> file.endsWith(".json"))
                        .map(file -> file.substring(0, file.length() - ".json".length()))
                        .filter(name -> isName(name) && !isBuiltIn(name)).forEach(own::add);
                names.addAll(own);
            } catch (IOException unreadable) {
                com.dwurdy.straja.StrajaMod.LOGGER.warn("Cannot read the presets in {}", folder, unreadable);
            }
        }
        return names;
    }

    /** Null when there is no such preset. */
    public Preset read(String name) throws IOException {
        if (!isName(name)) return null;
        if (name.equals(FULL_ROLEPLAY)) return defaults();
        String text;
        if (name.equals(SIMPLE_JAIL)) {
            try (InputStream file = SettingPresets.class.getResourceAsStream(
                    "/data/straja/config_presets/" + name + ".json")) {
                if (file == null) throw new IOException("Missing from the mod file: " + name);
                text = new String(file.readAllBytes(), StandardCharsets.UTF_8);
            }
        } else {
            Path file = folder.resolve(name + ".json");
            if (!Files.isRegularFile(file)) return null;
            text = Files.readString(file);
        }
        try {
            return parse(name, JsonParser.parseString(text).getAsJsonObject());
        } catch (JsonParseException | IllegalStateException notAPreset) {
            throw new IOException(notAPreset.getMessage(), notAPreset);
        }
    }

    private static Preset defaults() {
        var settings = new LinkedHashMap<Setting, Object>();
        for (Setting setting : StrajaSettings.all()) {
            if (!setting.isFileOnly()) settings.put(setting, setting.defaultValue());
        }
        return new Preset(FULL_ROLEPLAY, "", settings, List.of());
    }

    private static Preset parse(String name, JsonObject json) {
        var settings = new LinkedHashMap<Setting, Object>();
        var problems = new ArrayList<String>();
        JsonObject lines = json.has("settings") ? json.getAsJsonObject("settings") : new JsonObject();
        for (var line : lines.entrySet()) {
            Setting setting = StrajaSettings.find(line.getKey());
            Object value = setting == null || setting.isFileOnly() ? null : read(line.getValue(), setting);
            if (value == null || !setting.accepts(value)) problems.add(line.getKey() + ": " + line.getValue());
            else settings.put(setting, value);
        }
        String description = json.has("description") ? json.get("description").getAsString() : "";
        return new Preset(name, description, settings, problems);
    }

    /** Null when the JSON is not the kind of value the setting holds. */
    private static Object read(JsonElement json, Setting setting) {
        Object example = setting.defaultValue();
        try {
            if (example instanceof List<?>) {
                var list = new ArrayList<Object>();
                for (JsonElement entry : json.getAsJsonArray()) {
                    JsonPrimitive single = entry.getAsJsonPrimitive();
                    list.add(single.isNumber() ? (Object) single.getAsInt() : single.getAsString());
                }
                return list;
            }
            JsonPrimitive single = json.getAsJsonPrimitive();
            if (example instanceof Boolean) return single.isBoolean() ? single.getAsBoolean() : null;
            if (example instanceof Integer) return single.isNumber() ? (Object) single.getAsBigDecimal().intValueExact() : null;
            if (example instanceof Double) return single.isNumber() ? (Object) single.getAsDouble() : null;
            return single.isString() ? single.getAsString() : null;
        } catch (IllegalStateException | ArithmeticException | NumberFormatException otherKind) {
            return null;
        }
    }

    public void save(String name, String description, Map<Setting, Object> settings) throws IOException {
        if (!isName(name) || isBuiltIn(name)) throw new IllegalArgumentException(name);
        var lines = new JsonObject();
        settings.forEach((setting, value) -> lines.add(setting.path(), toJson(value)));
        var json = new JsonObject();
        json.addProperty("description", description);
        json.add("settings", lines);
        Files.createDirectories(folder);
        Files.writeString(folder.resolve(name + ".json"), GSON.toJson(json) + "\n");
    }

    private static JsonElement toJson(Object value) {
        if (value instanceof List<?> list) {
            var array = new JsonArray();
            list.forEach(entry -> array.add(toJson(entry)));
            return array;
        }
        if (value instanceof Boolean single) return new JsonPrimitive(single);
        if (value instanceof Number single) return new JsonPrimitive(single);
        return new JsonPrimitive(String.valueOf(value));
    }
}
