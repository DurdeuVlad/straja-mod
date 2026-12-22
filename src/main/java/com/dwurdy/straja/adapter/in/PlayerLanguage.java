package com.dwurdy.straja.adapter.in;

import com.dwurdy.straja.config.StrajaServerConfig;
import com.dwurdy.straja.domain.model.Tr;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * Builds what only one player sees (desks, forms, status answers) in the
 * language of that player's game. Records and messages other people read stay
 * in the server's language, so never write to a store here.
 */
public final class PlayerLanguage {
    private PlayerLanguage() {}

    public static <T> T build(Player viewer, Supplier<T> screen) {
        if (!(viewer instanceof ServerPlayer player) || !enabled()) return screen.get();
        return Tr.in(player.clientInformation().language(), screen);
    }

    public static void show(Player viewer, Runnable screen) {
        build(viewer, () -> {
            screen.run();
            return null;
        });
    }

    private static boolean enabled() {
        try {
            return StrajaServerConfig.PLAYER_LANGUAGE.get();
        } catch (RuntimeException configNotLoaded) {
            return false;
        }
    }
}
