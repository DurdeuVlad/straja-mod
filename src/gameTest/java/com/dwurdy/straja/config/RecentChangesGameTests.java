package com.dwurdy.straja.config;

import com.electronwill.nightconfig.core.CommentedConfig;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** A setting changed while the game reads the file again must not fall back. Uses a small config of its own. */
@GameTestHolder("straja")
@PrefixGameTestTemplate(false)
public class RecentChangesGameTests {
    private final ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
    private final ModConfigSpec.IntValue first = builder.defineInRange("first", 1, 0, 100);
    private final ModConfigSpec.IntValue second = builder.defineInRange("second", 1, 0, 100);
    private final ModConfigSpec spec = builder.build();

    /** What NeoForge does with a file it has read. */
    private void read(int firstValue, int secondValue) throws ReflectiveOperationException {
        CommentedConfig config = CommentedConfig.inMemory();
        config.set("first", firstValue);
        config.set("second", secondValue);
        spec.correct(config);
        var loaded = Class.forName("net.neoforged.fml.config.LoadedConfig").getDeclaredConstructors()[0];
        loaded.setAccessible(true);
        spec.acceptConfig((IConfigSpec.ILoadedConfig) loaded.newInstance(config, null, null));
    }

    @GameTest(template = "empty")
    public static void aChangeSurvivesAnOlderFile(GameTestHelper helper) throws ReflectiveOperationException {
        var file = new RecentChangesGameTests();
        file.read(1, 1);
        RecentChanges.set(file.spec, file.first, 5);
        RecentChanges.set(file.spec, file.second, 5);
        RecentChanges.set(file.spec, file.second, 6);
        file.read(5, 1);

        helper.assertTrue(RecentChanges.keep(file.spec, System.nanoTime()), "a change was lost");
        helper.assertTrue(file.first.get() == 5 && file.second.get() == 6, "the newest changes are back");
        helper.assertFalse(RecentChanges.keep(file.spec, System.nanoTime()), "nothing is lost any more");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aLaterEditOfTheFileCounts(GameTestHelper helper) throws ReflectiveOperationException {
        var file = new RecentChangesGameTests();
        file.read(1, 1);
        RecentChanges.set(file.spec, file.first, 5);
        file.read(5, 9);
        helper.assertFalse(RecentChanges.keep(file.spec, System.nanoTime()), "an edit of another setting is no loss");
        file.read(8, 9);
        helper.assertFalse(RecentChanges.keep(file.spec, System.nanoTime() + 2 * RecentChanges.KEEP_NANOS), "later edit");
        helper.assertTrue(file.first.get() == 8 && file.second.get() == 9, "the file wins");
        helper.succeed();
    }
}
