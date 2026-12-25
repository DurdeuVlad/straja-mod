package com.dwurdy.straja.adapter.in.network;

import com.dwurdy.straja.compat.StreamCodec;
import com.dwurdy.straja.compat.Net;
import com.dwurdy.straja.application.port.in.CustodyRoleplayUseCase.VisualState;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Server-to-client custody visual state. It is intentionally a tiny render
 * projection: the client cannot use it to authorize movement, damage,
 * release, or custody actions.
 */
public record CustodyVisualPayload(UUID playerId, byte mode, byte restraint, boolean blindfolded) {
    public static final byte NORMAL = 0;
    public static final byte FAINT = 1;
    public static final byte CARRIED = 2;
    public static final byte RESTRAINED = 3;
    public static final byte NO_RESTRAINT = 0;
    public static final byte ROPE = 1;
    public static final byte CUFFS = 2;


    public static final StreamCodec<CustodyVisualPayload> CODEC =
            StreamCodec.of(
                    (buf, payload) -> {
                        buf.writeUUID(payload.playerId());
                        buf.writeByte(payload.mode());
                        buf.writeByte(payload.restraint());
                        buf.writeBoolean(payload.blindfolded());
                    },
                    buf -> new CustodyVisualPayload(
                            buf.readUUID(), buf.readByte(), buf.readByte(), buf.readBoolean()));

    private static volatile Consumer<CustodyVisualPayload> clientConsumer = payload -> {};

    public static void register() {
        Net.playToClient(CustodyVisualPayload.class, CODEC, payload -> clientConsumer.accept(payload));
    }

    public static void setClientConsumer(Consumer<CustodyVisualPayload> consumer) {
        clientConsumer = consumer == null ? payload -> {} : consumer;
    }

    public static CustodyVisualPayload from(VisualState state) {
        byte mode = switch (state.mode()) {
            case NORMAL -> NORMAL;
            case FAINT -> FAINT;
            case CARRIED -> CARRIED;
            case RESTRAINED -> RESTRAINED;
        };
        byte restraint = switch (state.restraint()) {
            case NONE -> NO_RESTRAINT;
            case ROPE -> ROPE;
            case CUFFS -> CUFFS;
        };
        return new CustodyVisualPayload(state.playerId(), mode, restraint, state.blindfolded());
    }
}
