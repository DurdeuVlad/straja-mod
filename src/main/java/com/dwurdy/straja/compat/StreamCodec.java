package com.dwurdy.straja.compat;

import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraft.network.FriendlyByteBuf;

/** How a message is written to and read from the network. */
public record StreamCodec<T>(BiConsumer<T, FriendlyByteBuf> encoder, Function<FriendlyByteBuf, T> decoder) {
    public static <T> StreamCodec<T> of(BiConsumer<FriendlyByteBuf, T> encoder,
                                        Function<FriendlyByteBuf, T> decoder) {
        return new StreamCodec<>((value, buf) -> encoder.accept(buf, value), decoder);
    }
}
