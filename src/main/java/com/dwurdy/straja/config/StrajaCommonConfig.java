package com.dwurdy.straja.config;

import com.dwurdy.straja.StrajaMod;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Settings that stay on the machine that reads them: {@code config/straja-common.toml}.
 * NeoForge shares the whole text of a SERVER config with every client that joins and
 * never shares a COMMON one, so links, passwords and tokens belong here.
 */
public final class StrajaCommonConfig {
    public static final ModConfigSpec.ConfigValue<String> DISCORD_WEBHOOK_URL;
    public static final ModConfigSpec SPEC;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("outbound");
        DISCORD_WEBHOOK_URL = builder.comment(
                        "Discord webhook link for important events. Blank: nothing is sent to Discord.",
                        "Only the server needs it. Applies after a restart. Anyone who has this link",
                        "can post in your channel, so keep it to yourself.")
                .define("discordWebhookUrl", "");
        builder.pop();
        SPEC = builder.build();
    }

    private StrajaCommonConfig() {}

    /**
     * Moves a webhook link out of {@code straja-server.toml}. The world's own copy in
     * {@code serverconfig/} is covered too, because this reads whichever file was loaded.
     * It runs before players can join, and again whenever the file is edited.
     */
    public static void onServerConfig(ModConfigEvent event) {
        // A client also gets here with the settings of the server it joined. Those
        // have no file, and nothing of them may be stored on the player's computer.
        if (event.getConfig().getSpec() != StrajaServerConfig.SPEC || !isFile(event)) return;
        try {
            moveWebhook();
        } catch (RuntimeException cannotWrite) {
            StrajaMod.LOGGER.error("The Discord webhook link could not be moved out of straja-server.toml. "
                    + "Move it to config/straja-common.toml by hand and leave the old line blank.", cannotWrite);
        }
    }

    /** True when a link was moved. */
    public static boolean moveWebhook() {
        String old = StrajaServerConfig.OLD_DISCORD_WEBHOOK_URL.get();
        if (old.isBlank()) return false;
        // The new file is written first: if that fails, the link is still in the old one.
        DISCORD_WEBHOOK_URL.set(old.trim());
        SPEC.save();
        StrajaServerConfig.OLD_DISCORD_WEBHOOK_URL.set("");
        StrajaServerConfig.SPEC.save();
        StrajaMod.LOGGER.warn("The Discord webhook link moved from straja-server.toml to config/straja-common.toml. "
                + "Players who joined before could read the old file: delete that webhook in Discord, "
                + "make a new one and put its link in config/straja-common.toml.");
        return true;
    }

    private static boolean isFile(ModConfigEvent event) {
        try {
            return event.getConfig().getFullPath() != null;
        } catch (IllegalStateException noFile) {
            return false;
        }
    }
}
