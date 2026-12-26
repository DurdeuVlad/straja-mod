package com.dwurdy.straja.gametest;

import com.dwurdy.straja.bootstrap.StrajaRuntime;
import com.dwurdy.straja.config.SettingPresets;
import com.dwurdy.straja.config.StrajaServerConfig;
import com.dwurdy.straja.config.StrajaSettings;
import com.dwurdy.straja.domain.model.PolicyRegistry;
import com.dwurdy.straja.domain.model.SettingText;
import com.dwurdy.straja.domain.model.StrajaPolicies;
import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.toml.TomlFormat;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** The config file, {@code /straja config} and the presets, against the real spec. */
@GameTestHolder("straja")
@PrefixGameTestTemplate(false)
public class SettingsGameTests {
    /** These change shared settings, so no other test may run beside them. */
    private static final String BATCH = "strajaSettings";

    @GameTest(template = "empty")
    public static void everySettingExplainsItselfAndCanBeTyped(GameTestHelper helper) {
        var wrong = new ArrayList<String>();
        for (var setting : StrajaSettings.all()) {
            Object value = setting.defaultValue();
            if (setting.comment().length() < 10) wrong.add(setting.path() + ": no explanation");
            if (setting.comment().contains("\u2014")) wrong.add(setting.path() + ": long dash");
            if (!setting.accepts(value)) wrong.add(setting.path() + ": refuses its default");
            Object typed = SettingText.read(SettingText.write(value), value);
            if (!typed.equals(value)) wrong.add(setting.path() + ": " + value + " reads back as " + typed);
        }
        helper.assertTrue(wrong.isEmpty(), String.join("; ", wrong));
        helper.assertTrue(StrajaSettings.all().size() > 400, "settings: " + StrajaSettings.all().size());
        helper.assertTrue(StrajaSettings.find("outbound.discordWebhookUrl") == null, "the old link key is never shown");
        helper.succeed();
    }

    /** An update must not change how a server plays: the file's defaults are the game's defaults. */
    @GameTest(template = "empty", batch = BATCH)
    public static void defaultsOfTheFileAreTheDefaultsOfTheGame(GameTestHelper helper) throws Exception {
        // The commissioner a former run pinned stays in the file; no command changes that.
        for (var setting : StrajaSettings.all()) {
            helper.assertTrue(setting.isFileOnly() || !setting.isChanged(),
                    "the test world must run on defaults: " + setting.path());
        }
        var fromFile = StrajaServerConfig.toPolicies();
        var inCode = new StrajaPolicies();
        var different = new ArrayList<String>();
        for (var field : StrajaPolicies.class.getFields()) {
            if (java.lang.reflect.Modifier.isStatic(field.getModifiers())
                    || field.getName().equals("commissionerName")
                    || field.getName().equals("commissionerUuid")) continue;
            if (!Objects.equals(field.get(fromFile), field.get(inCode))) {
                different.add(field.getName() + ": " + field.get(fromFile) + " / " + field.get(inCode));
            }
        }
        helper.assertTrue(different.isEmpty(), String.join("; ", different));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void everyPolicyKeyBelongsToASetting(GameTestHelper helper) {
        var covered = StrajaSettings.all().stream().map(setting -> PolicyRegistry.keyOfSetting(setting.path()))
                .filter(Objects::nonNull).toList();
        var lost = PolicyRegistry.keys().keySet().stream().filter(key -> !covered.contains(key))
                // Coins have no setting, and downed.durationSeconds is another name of downed.cooldownSeconds.
                .filter(key -> !List.of("economy.coinItems", "downed.durationSeconds").contains(key)).toList();
        helper.assertTrue(lost.isEmpty(), "policy keys without a setting: " + lost);
        helper.succeed();
    }

    /** Whatever is missing when Forge opens the file, Forge adds in place while its watcher reads it. */
    @GameTest(template = "empty")
    public static void anUpdateCompletesTheFileBeforeForgeOpensIt(GameTestHelper helper) throws Exception {
        String older = "[escape]\n\tdigClicks = 31\n";
        String unreadable = "[escape\ndigClicks = ";
        Path folder = Files.createTempDirectory("straja-settings");
        Path file = folder.resolve("own.toml");
        Path shipped = folder.resolve("shipped.toml");
        try {
            StrajaServerConfig.completeFile(file, shipped);
            helper.assertFalse(Files.exists(file), "without any file Forge creates it");

            Files.writeString(shipped, older);
            StrajaServerConfig.completeFile(file, shipped);
            helper.assertTrue(isComplete(file, 31), "the file of a modpack is completed and keeps its values");
            helper.assertTrue(Files.readString(shipped).equals(older), "the file of a modpack itself stays as it is");

            Files.writeString(file, older.replace("31", "47"));
            StrajaServerConfig.completeFile(file, shipped);
            helper.assertTrue(isComplete(file, 47), "the owner's file wins and keeps its values");

            String noted = Files.readString(file) + "\n#a note of the owner\n";
            Files.writeString(file, noted);
            StrajaServerConfig.completeFile(file, shipped);
            helper.assertTrue(Files.readString(file).equals(noted), "a complete file is not written again");

            Files.writeString(file, unreadable);
            StrajaServerConfig.completeFile(file, shipped);
            helper.assertTrue(Files.readString(file).equals(unreadable), "a file with a mistake stays as it is");
        } finally {
            Files.deleteIfExists(file);
            Files.deleteIfExists(shipped);
            Files.delete(folder);
        }
        helper.succeed();
    }

    private static boolean isComplete(Path file, int digClicks) throws IOException {
        CommentedConfig settings = TomlFormat.instance().createParser().parse(Files.readString(file));
        return StrajaServerConfig.SPEC.isCorrect(settings) && settings.getInt("escape.digClicks") == digClicks;
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void commandsChangeTheRunningGameAndTheFile(GameTestHelper helper) throws Exception {
        var policies = StrajaRuntime.get().policies();
        try {
            run(helper, "config set quiz.enabled false");
            helper.assertFalse(policies.quizEnabled, "applied at once");
            run(helper, "config set whip.damage 99999");
            helper.assertTrue(policies.whipDamage == 1.0, "a number out of range is refused");
            run(helper, "config add escape.contrabandItems #minecraft:swords");
            helper.assertTrue(policies.contrabandItems.contains("#minecraft:swords"), "added");
            run(helper, "config remove escape.contrabandItems #minecraft:swords");
            helper.assertFalse(policies.contrabandItems.contains("#minecraft:swords"), "removed");
            run(helper, "config remove mask.itemIds minecraft:carved_pumpkin");
            helper.assertTrue(StrajaSettings.find("mask.itemIds").isChanged(), "an item less is a change");
            run(helper, "config add mask.itemIds minecraft:carved_pumpkin");
            helper.assertFalse(StrajaSettings.find("mask.itemIds").isChanged(), "the same items in another order are not");
            run(helper, "config set testing.enableTestCommands true");
            helper.assertFalse(StrajaServerConfig.TEST_COMMANDS_ENABLED.get(), "no command opens the test surface");
            run(helper, "policy set timers.quizCooldownMinutes 25");
            run(helper, "config set timers.quizCooldownMinutes 30");
            helper.assertTrue(policies.quizCooldownMinutes == 30, "the newer command wins");
        } finally {
            run(helper, "config preset apply full-roleplay confirm");
        }
        helper.assertTrue(policies.quizEnabled && policies.quizCooldownMinutes == 10, "back to the defaults");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void presetsNeedAConfirmationAndCanBeUndone(GameTestHelper helper) throws Exception {
        var policies = StrajaRuntime.get().policies();
        var jail = StrajaRuntime.presets().read(SettingPresets.SIMPLE_JAIL);
        helper.assertTrue(jail.problems().isEmpty(), "simple-jail: " + jail.problems());
        try {
            run(helper, "config set bounty.enabled false");
            run(helper, "config preset apply simple-jail");
            helper.assertTrue(policies.manhuntEnabled, "looking changes nothing");
            run(helper, "config preset apply simple-jail confirm");
            helper.assertFalse(policies.manhuntEnabled || policies.quizEnabled || policies.armyEnabled, "applied");
            helper.assertTrue(policies.prisonEnabled && policies.finesEnabled, "the jail itself stays");
            run(helper, "config preset apply previous confirm");
            helper.assertTrue(policies.manhuntEnabled && !policies.bountyEnabled, "undone, own change kept");
        } finally {
            run(helper, "config preset apply full-roleplay confirm");
        }
        helper.succeed();
    }

    private static void run(GameTestHelper helper, String command) {
        var server = helper.getLevel().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "straja " + command);
    }
}
