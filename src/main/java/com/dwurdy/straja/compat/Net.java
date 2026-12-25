package com.dwurdy.straja.compat;

import com.dwurdy.straja.StrajaMod;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** Straja's one network channel. Every handler runs on the main thread. */
public final class Net {
    private static final String PROTOCOL = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(StrajaMod.MOD_ID, "main"),
            () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);
    private static int nextId;

    private Net() {}

    public static <T> void playToServer(Class<T> type, StreamCodec<T> codec,
                                        BiConsumer<T, ServerPlayer> handler) {
        CHANNEL.registerMessage(nextId++, type, codec.encoder(), codec.decoder(), (message, source) -> {
            var context = source.get();
            context.enqueueWork(() -> {
                ServerPlayer sender = context.getSender();
                if (sender != null) handler.accept(message, sender);
            });
            context.setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }

    public static <T> void playToClient(Class<T> type, StreamCodec<T> codec, Consumer<T> handler) {
        CHANNEL.registerMessage(nextId++, type, codec.encoder(), codec.decoder(), (message, source) -> {
            var context = source.get();
            context.enqueueWork(() -> handler.accept(message));
            context.setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void sendToServer(Object message) {
        CHANNEL.sendToServer(message);
    }

    /** Sends to a player whose game has Straja; fake and test players have no such connection. */
    public static void sendToPlayer(ServerPlayer player, Object message) {
        if (hasChannel(player)) CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), message);
    }

    public static boolean hasChannel(ServerPlayer player) {
        return player != null && player.connection != null
                && player.connection.connection.channel() != null
                && CHANNEL.isRemotePresent(player.connection.connection);
    }
}
