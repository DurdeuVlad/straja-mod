package com.dwurdy.straja.adapter.in.command;

import com.dwurdy.straja.adapter.in.PlayerLanguage;
import com.dwurdy.straja.bootstrap.StrajaRuntime;
import com.dwurdy.straja.config.SettingPresets;
import com.dwurdy.straja.config.StrajaServerConfig;
import com.dwurdy.straja.config.StrajaSettings;
import com.dwurdy.straja.config.StrajaSettings.Setting;
import com.dwurdy.straja.domain.model.AuditActions;
import com.dwurdy.straja.domain.model.AuditResults;
import com.dwurdy.straja.domain.model.SettingText;
import com.dwurdy.straja.domain.model.Tr;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code /straja config}: every setting of {@code straja-server.toml} from the
 * game, the console or a command block. A change is saved and applied at once.
 */
final class ConfigCommand {
    private static final String ROOT = "/straja config";
    private static final int SEARCH_LIMIT = 25;
    private static final int VALUE_PREVIEW = 80;

    private ConfigCommand() {}

    static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("config")
                .executes(c -> show(c, ConfigCommand::overview))
                .then(Commands.literal("list")
                        .executes(c -> show(c, ConfigCommand::overview))
                        .then(word("section", ConfigCommand::suggestSections)
                                .executes(c -> show(c, reply -> section(reply, text(c, "section"))))))
                .then(Commands.literal("changed").executes(c -> show(c, ConfigCommand::changed)))
                .then(Commands.literal("search").then(rest("text", null)
                        .executes(c -> show(c, reply -> search(reply, text(c, "text"))))))
                .then(Commands.literal("get").then(word("key", (c, b) -> suggestKeys(b, false))
                        .executes(c -> show(c, reply -> withSetting(reply, c, setting -> details(reply, setting))))))
                .then(Commands.literal("set").then(word("key", (c, b) -> suggestKeys(b, false))
                        .then(rest("value", ConfigCommand::suggestValues)
                                .executes(c -> show(c, reply -> withSetting(reply, c,
                                        setting -> set(reply, setting, text(c, "value"))))))))
                .then(Commands.literal("reset").then(word("key", (c, b) -> suggestKeys(b, false))
                        .executes(c -> show(c, reply -> withSetting(reply, c,
                                setting -> change(reply, setting, setting.defaultValue()))))))
                .then(Commands.literal("add").then(word("key", (c, b) -> suggestKeys(b, true))
                        .then(rest("entry", null)
                                .executes(c -> show(c, reply -> withList(reply, c,
                                        setting -> add(reply, setting, text(c, "entry"))))))))
                .then(Commands.literal("remove").then(word("key", (c, b) -> suggestKeys(b, true))
                        .then(rest("entry", ConfigCommand::suggestEntries)
                                .executes(c -> show(c, reply -> withList(reply, c,
                                        setting -> remove(reply, setting, text(c, "entry"))))))))
                .then(presetNode());
    }

    private static LiteralArgumentBuilder<CommandSourceStack> presetNode() {
        return Commands.literal("preset")
                .executes(c -> show(c, ConfigCommand::presets))
                .then(Commands.literal("list").executes(c -> show(c, ConfigCommand::presets)))
                .then(Commands.literal("show").then(word("preset", ConfigCommand::suggestPresets)
                        .executes(c -> show(c, reply -> preset(reply, text(c, "preset"), false)))))
                .then(Commands.literal("apply").then(word("preset", ConfigCommand::suggestPresets)
                        .executes(c -> show(c, reply -> preset(reply, text(c, "preset"), false)))
                        .then(Commands.literal("confirm")
                                .executes(c -> show(c, reply -> preset(reply, text(c, "preset"), true))))))
                .then(Commands.literal("save").then(word("preset", null)
                        .executes(c -> show(c, reply -> savePreset(reply, text(c, "preset"))))));
    }

    // ------------------------------------------------------------ reading

    private static void overview(Reply reply) {
        long changed = StrajaSettings.all().stream().filter(Setting::isChanged).count();
        reply.title(Tr.t("Straja settings: %s, %s of them changed. File: %s",
                StrajaSettings.all().size(), changed, StrajaServerConfig.fileName()));
        MutableComponent sections = Component.empty();
        for (var section : StrajaSettings.bySection().entrySet()) {
            long own = section.getValue().stream().filter(Setting::isChanged).count();
            if (!sections.getSiblings().isEmpty()) sections.append(", ");
            sections.append(Component.literal(own == 0 ? section.getKey() : section.getKey() + " (" + own + ")")
                    .withStyle(style -> style.withColor(own == 0 ? ChatFormatting.WHITE : ChatFormatting.GOLD)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                                    ROOT + " list " + section.getKey()))));
        }
        reply.line(sections);
        reply.line(Tr.t("Open a section: %s list <section>. Find a setting: %s search <word>.", ROOT, ROOT));
        reply.line(Tr.t("Ready-made setups: %s preset", ROOT));
    }

    private static void section(Reply reply, String name) {
        var settings = StrajaSettings.bySection().entrySet().stream()
                .filter(section -> section.getKey().equalsIgnoreCase(name)).findFirst().orElse(null);
        if (settings == null) {
            reply.fail(Tr.t("There is no section \"%s\". %s shows them all.", name, ROOT));
            return;
        }
        reply.title("[" + settings.getKey() + "]");
        settings.getValue().forEach(setting -> reply.line(row(setting)));
    }

    private static void changed(Reply reply) {
        var changed = StrajaSettings.all().stream().filter(Setting::isChanged).toList();
        reply.title(Tr.t("Changed settings: %s", changed.size()));
        changed.forEach(setting -> reply.line(row(setting)));
    }

    private static void search(Reply reply, String words) {
        var found = StrajaSettings.search(words);
        if (found.isEmpty()) {
            reply.fail(Tr.t("No setting mentions \"%s\".", words));
            return;
        }
        reply.title(Tr.t("Settings about \"%s\": %s", words, found.size()));
        found.stream().limit(SEARCH_LIMIT).forEach(setting -> reply.line(row(setting)));
        if (found.size() > SEARCH_LIMIT) reply.line(Tr.t("and %s more; add a word", found.size() - SEARCH_LIMIT));
    }

    private static void details(Reply reply, Setting setting) {
        reply.title(setting.path() + " = " + SettingText.write(setting.get()));
        // The comment names default and range, except for the default of a list.
        for (String line : setting.comment().split("\n")) reply.line(line.strip());
        if (setting.isChanged()) {
            reply.line(Tr.t("Back to the default: %s reset %s", ROOT, setting.path()));
        }
        String override = reply.runtime.settings().overrideOf(setting.path());
        if (override != null) {
            reply.line(Tr.t("An older \"/straja policy set\" overrides this with: %s. "
                    + "Setting it here removes that.", override));
        }
    }

    /** One line of a list: click to edit it, point at it to read what it does. */
    private static Component row(Setting setting) {
        String value = SettingText.write(setting.get());
        String shown = value.length() > VALUE_PREVIEW ? value.substring(0, VALUE_PREVIEW) + "..." : value;
        return Component.literal(setting.path() + " = ").append(Component.literal(shown)
                        .withStyle(setting.isChanged() ? ChatFormatting.GOLD : ChatFormatting.GRAY))
                .withStyle(style -> style
                        .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND,
                                ROOT + " set " + setting.path() + " " + (value.length() > VALUE_PREVIEW ? "" : value)))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                Component.literal(setting.comment()))));
    }

    // ------------------------------------------------------------ changing

    private static void set(Reply reply, Setting setting, String raw) {
        Object value;
        try {
            value = SettingText.read(raw, setting.defaultValue());
        } catch (IllegalArgumentException notThatKind) {
            reply.fail(expected(setting));
            return;
        }
        change(reply, setting, value);
    }

    private static void add(Reply reply, Setting setting, String raw) {
        var example = (List<?>) setting.defaultValue();
        try {
            change(reply, setting, SettingText.with((List<?>) setting.get(), SettingText.entry(raw, example), example));
        } catch (NumberFormatException notANumber) {
            reply.fail(expected(setting));
        }
    }

    private static void remove(Reply reply, Setting setting, String entry) {
        var left = SettingText.without((List<?>) setting.get(), entry);
        if (left == null) {
            reply.fail(Tr.t("%s has no entry \"%s\". It holds: %s", setting.path(), entry,
                    SettingText.write(setting.get())));
            return;
        }
        change(reply, setting, left);
    }

    private static void change(Reply reply, Setting setting, Object value) {
        if (setting.isFileOnly()) {
            reply.fail(Tr.t("%s decides who controls the server, so it changes only in %s, before a restart.",
                    setting.path(), StrajaServerConfig.fileName()));
            return;
        }
        if (value instanceof List<?> list) {
            Object bad = setting.firstBadEntry(list);
            if (bad != null) {
                var example = (List<?>) setting.defaultValue();
                reply.fail(example.isEmpty() ? Tr.t("%s does not take the entry \"%s\".", setting.path(), bad)
                        : Tr.t("%s does not take the entry \"%s\". Example: %s", setting.path(), bad, example.get(0)));
                return;
            }
        }
        if (!setting.accepts(value)) {
            reply.fail(expected(setting));
            return;
        }
        String before = SettingText.write(setting.get());
        if (!write(reply, Map.of(setting, value), setting.path() + "=" + SettingText.write(value))) return;
        reply.done(Tr.t("%s: %s → %s", setting.path(), before, SettingText.write(setting.get())));
        reply.line(setting.needsRestart() ? Tr.t("Saved. Applies after a server restart.")
                : Tr.t("Saved and applied."));
        for (String unknown : StrajaRuntime.unknownIds()) {
            if (unknown.startsWith(setting.path() + ":")) {
                reply.line(Tr.t("No installed mod has this item or block: %s", unknown));
            }
        }
    }

    private static String expected(Setting setting) {
        var range = setting.range();
        if (range != null) {
            return Tr.t("%s takes a number from %s to %s.", setting.path(), range.getMin(), range.getMax());
        }
        if (setting.defaultValue() instanceof Boolean) return Tr.t("%s takes true or false.", setting.path());
        if (setting.isList()) return Tr.t("%s takes entries separated by \";\", or [] for none.", setting.path());
        return Tr.t("%s does not take that. What it takes: %s", setting.path(),
                setting.comment().replaceAll("\\s*\n\\s*", " "));
    }

    /** Saves the file, tells the running game and notes who did it. */
    private static boolean write(Reply reply, Map<Setting, Object> values, String summary) {
        try {
            StrajaSettings.write(values);
        } catch (RuntimeException notSaved) {
            com.dwurdy.straja.StrajaMod.LOGGER.error("Could not save {}", StrajaServerConfig.fileName(), notSaved);
            reply.fail(Tr.t("%s could not be saved; the server log says why.", StrajaServerConfig.fileName()));
            return false;
        }
        reply.runtime.settings().forgetOverrides(values.keySet().stream().map(Setting::path).toList());
        reply.runtime.applySettings();
        reply.runtime.audit().record(AuditActions.CONFIG_SET, reply.name(), reply.uuid(),
                reply.name(), reply.uuid(), AuditResults.SUCCESS, summary);
        return true;
    }

    // ------------------------------------------------------------ presets

    private static void presets(Reply reply) {
        reply.title(Tr.t("Ready-made setups. Nothing changes until you confirm one."));
        for (String name : StrajaRuntime.presets().names()) {
            reply.line(Component.literal(name).withStyle(style -> style.withColor(ChatFormatting.WHITE)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, ROOT + " preset show " + name)))
                    .append(Component.literal(": " + describe(name)).withStyle(ChatFormatting.GRAY)));
        }
        reply.line(Tr.t("Look at one: %s preset show <name>. Keep your own settings as one: %s preset save <name>.",
                ROOT, ROOT));
    }

    private static String describe(String name) {
        if (name.equals(SettingPresets.FULL_ROLEPLAY)) {
            return Tr.t("Everything Straja has, as it comes: all settings back to their defaults.");
        }
        if (name.equals(SettingPresets.SIMPLE_JAIL)) {
            return Tr.t("Guards, cuffs, fines, cells and sentences. No exam, no paperwork, no way to break out.");
        }
        if (name.equals(SettingPresets.PREVIOUS)) return Tr.t("What the last preset you applied replaced.");
        try {
            var preset = StrajaRuntime.presets().read(name);
            return preset == null ? "" : preset.description();
        } catch (IOException broken) {
            return Tr.t("This file cannot be read: %s", broken.getMessage());
        }
    }

    private static void preset(Reply reply, String name, boolean confirmed) {
        SettingPresets.Preset preset;
        try {
            preset = StrajaRuntime.presets().read(name.toLowerCase(Locale.ROOT));
        } catch (IOException broken) {
            reply.fail(Tr.t("This file cannot be read: %s", broken.getMessage()));
            return;
        }
        if (preset == null) {
            reply.fail(Tr.t("There is no preset \"%s\". %s preset shows them all.", name, ROOT));
            return;
        }
        if (!preset.problems().isEmpty()) {
            reply.fail(Tr.t("The preset \"%s\" has lines that do not fit this version of Straja:", name));
            preset.problems().forEach(reply::line);
            return;
        }
        var changes = new LinkedHashMap<Setting, Object>();
        preset.settings().forEach((setting, value) -> {
            if (!SettingText.same(setting.get(), value)) changes.put(setting, value);
        });
        if (changes.isEmpty()) {
            reply.done(Tr.t("Your settings already match the preset \"%s\".", preset.name()));
            return;
        }
        if (!confirmed) {
            reply.title(Tr.t("The preset \"%s\" changes this many settings: %s", preset.name(), changes.size()));
            changes.forEach((setting, value) -> reply.line(setting.path() + ": "
                    + shorten(SettingText.write(setting.get())) + " → " + shorten(SettingText.write(value))));
            String confirm = ROOT + " preset apply " + preset.name() + " confirm";
            reply.line(Component.literal(Tr.t("Apply it: %s", confirm)).withStyle(style -> style
                    .withColor(ChatFormatting.GOLD)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, confirm))));
            return;
        }
        var replaced = new LinkedHashMap<Setting, Object>();
        changes.keySet().forEach(setting -> replaced.put(setting, setting.get()));
        try {
            StrajaRuntime.presets().save(SettingPresets.PREVIOUS, "", replaced);
        } catch (IOException noWayBack) {
            reply.fail(Tr.t("Nothing changed: your current settings could not be kept in config/straja/presets."));
            return;
        }
        if (!write(reply, changes, "preset " + preset.name())) return;
        reply.done(Tr.t("Applied the preset \"%s\". Settings changed and saved: %s", preset.name(), changes.size()));
        reply.line(Tr.t("Undo: %s preset apply %s confirm", ROOT, SettingPresets.PREVIOUS));
        if (changes.keySet().stream().anyMatch(Setting::needsRestart)) {
            reply.line(Tr.t("Some of them apply after a server restart."));
        }
    }

    private static void savePreset(Reply reply, String name) {
        if (!SettingPresets.isName(name) || SettingPresets.isBuiltIn(name) || name.equals(SettingPresets.PREVIOUS)) {
            reply.fail(Tr.t("Pick another name: small letters, digits, - and _, and not the name of a shipped preset."));
            return;
        }
        var changed = new LinkedHashMap<Setting, Object>();
        StrajaSettings.all().stream().filter(setting -> setting.isChanged() && !setting.isFileOnly())
                .forEach(setting -> changed.put(setting, setting.get()));
        try {
            StrajaRuntime.presets().save(name, "", changed);
        } catch (IOException notSaved) {
            reply.fail(Tr.t("The preset could not be saved: %s", notSaved.getMessage()));
            return;
        }
        reply.done(Tr.t("Saved your changed settings (%s) as config/straja/presets/%s.json. "
                + "Copy that file to use them on another server.", changed.size(), name));
    }

    private static String shorten(String value) {
        return value.length() > VALUE_PREVIEW ? value.substring(0, VALUE_PREVIEW) + "..." : value;
    }

    // ------------------------------------------------------------ plumbing

    /** Collects the answer, in the reader's language. */
    private static final class Reply {
        private final CommandSourceStack source;
        private final StrajaRuntime runtime;
        private int result = 1;

        private Reply(CommandSourceStack source, StrajaRuntime runtime) {
            this.source = source;
            this.runtime = runtime;
        }

        void title(String text) {
            line(Component.literal(text).withStyle(ChatFormatting.BOLD));
        }

        void done(String text) {
            line(Component.literal(text).withStyle(ChatFormatting.GREEN));
        }

        void line(String text) {
            line(Component.literal(text).withStyle(ChatFormatting.GRAY));
        }

        void line(Component text) {
            source.sendSystemMessage(text);
        }

        void fail(String text) {
            source.sendFailure(Component.literal(text));
            result = 0;
        }

        String name() {
            return source.getTextName();
        }

        String uuid() {
            ServerPlayer player = source.getPlayer();
            return (player == null ? ConsolePlayerGateway.CONSOLE_UUID : player.getUUID()).toString();
        }
    }

    private static int show(CommandContext<CommandSourceStack> c, Consumer<Reply> answer) {
        StrajaRuntime runtime = StrajaCommands.runtime(c.getSource());
        if (runtime == null) return 0;
        var reply = new Reply(c.getSource(), runtime);
        ServerPlayer player = c.getSource().getPlayer();
        if (player == null) answer.accept(reply);
        else PlayerLanguage.show(player, () -> answer.accept(reply));
        return reply.result;
    }

    private static void withSetting(Reply reply, CommandContext<CommandSourceStack> c, Consumer<Setting> use) {
        Setting setting = StrajaSettings.find(text(c, "key"));
        if (setting == null) {
            reply.fail(Tr.t("There is no setting \"%s\". Find it with %s search <word>.", text(c, "key"), ROOT));
            return;
        }
        use.accept(setting);
    }

    private static void withList(Reply reply, CommandContext<CommandSourceStack> c, Consumer<Setting> use) {
        withSetting(reply, c, setting -> {
            if (setting.isList()) use.accept(setting);
            else reply.fail(Tr.t("%s is not a list. Use %s set.", setting.path(), ROOT));
        });
    }

    private static String text(CommandContext<CommandSourceStack> c, String argument) {
        return StringArgumentType.getString(c, argument);
    }

    private interface Suggester {
        CompletableFuture<Suggestions> suggest(CommandContext<CommandSourceStack> c, SuggestionsBuilder builder);
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> word(String name, Suggester suggester) {
        return argument(name, StringArgumentType.word(), suggester);
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> rest(String name, Suggester suggester) {
        return argument(name, StringArgumentType.greedyString(), suggester);
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> argument(
            String name, StringArgumentType type, Suggester suggester) {
        var argument = Commands.argument(name, type);
        return suggester == null ? argument : argument.suggests(suggester::suggest);
    }

    /** Offers what contains the typed text, so "digging" finds escape.diggingEnabled. */
    private static CompletableFuture<Suggestions> offer(SuggestionsBuilder builder, Stream<String> options) {
        String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
        options.filter(option -> option.toLowerCase(Locale.ROOT).contains(typed)).forEach(builder::suggest);
        return builder.buildFuture();
    }

    private static CompletableFuture<Suggestions> suggestSections(CommandContext<CommandSourceStack> c,
                                                                  SuggestionsBuilder builder) {
        return offer(builder, StrajaSettings.bySection().keySet().stream());
    }

    private static CompletableFuture<Suggestions> suggestKeys(SuggestionsBuilder builder, boolean lists) {
        return offer(builder, StrajaSettings.all().stream()
                .filter(setting -> !lists || setting.isList()).map(Setting::path));
    }

    private static CompletableFuture<Suggestions> suggestValues(CommandContext<CommandSourceStack> c,
                                                                SuggestionsBuilder builder) {
        Setting setting = StrajaSettings.find(text(c, "key"));
        if (setting == null) return builder.buildFuture();
        if (setting.defaultValue() instanceof Boolean) return offer(builder, Stream.of("true", "false"));
        return offer(builder, Stream.of(SettingText.write(setting.get()), SettingText.write(setting.defaultValue()))
                .distinct());
    }

    private static CompletableFuture<Suggestions> suggestEntries(CommandContext<CommandSourceStack> c,
                                                                 SuggestionsBuilder builder) {
        Setting setting = StrajaSettings.find(text(c, "key"));
        if (setting == null || !setting.isList()) return builder.buildFuture();
        return offer(builder, new ArrayList<>((List<?>) setting.get()).stream().map(String::valueOf));
    }

    private static CompletableFuture<Suggestions> suggestPresets(CommandContext<CommandSourceStack> c,
                                                                 SuggestionsBuilder builder) {
        return offer(builder, StrajaRuntime.presets().names().stream());
    }
}
