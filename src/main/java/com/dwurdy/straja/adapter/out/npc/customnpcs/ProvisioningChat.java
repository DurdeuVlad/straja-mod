package com.dwurdy.straja.adapter.out.npc.customnpcs;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * Chat lines of the NPC setup screens. It calls Minecraft directly, because a
 * Forge 1.20.1 server has other method names than the source, so looking them
 * up by name fails. It is its own class so the provider stays loadable in the
 * Minecraft-free unit tests.
 */
final class ProvisioningChat {
    private ProvisioningChat() {}

    static void send(ServerPlayer player, String text) {
        player.sendSystemMessage(Component.literal(text));
    }
}
