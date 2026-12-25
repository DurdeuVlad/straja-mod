package com.dwurdy.straja.gametest;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;

/**
 * Test players with a connection. {@code GameTestHelper.makeMockServerPlayerInLevel}
 * of 1.20.1 gives them none, and Forge then crashes in {@code placeNewPlayer};
 * 1.21 adds this same in-memory channel itself.
 */
public final class MockPlayers {
    private MockPlayers() {}

    public static ServerPlayer inLevel(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var player = new ServerPlayer(server, helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "test-mock-player")) {
            @Override
            public boolean isSpectator() {
                return false;
            }

            @Override
            public boolean isCreative() {
                return true;
            }
        };
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, player);
        return player;
    }
}
