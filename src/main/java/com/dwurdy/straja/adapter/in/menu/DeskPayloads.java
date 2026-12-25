package com.dwurdy.straja.adapter.in.menu;

import com.dwurdy.straja.compat.StreamCodec;
import com.dwurdy.straja.compat.Net;
import java.util.function.Consumer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

/**
 * Desk GUI wire payloads. {@code desk_page} (server→client) replaces the
 * rendered page — the desk's {@code broadcastChanges} equivalent, since a
 * slotless menu has nothing to sync. {@code desk_click} (client→server)
 * carries only the session id, the page sequence the click saw, and the
 * widget slot — never an action id, label, or authorization data, so a forged
 * packet can only ever trigger a button the server itself rendered.
 */
public final class DeskPayloads {
    private static volatile Consumer<Page> clientPageConsumer = page -> {};

    private DeskPayloads() {}

    /** StrajaClient installs the screen-side consumer at client bootstrap. */
    public static void setClientPageConsumer(Consumer<Page> consumer) {
        clientPageConsumer = consumer == null ? page -> {} : consumer;
    }

    public static void register() {
        Net.playToClient(Page.class, Page.CODEC, page -> clientPageConsumer.accept(page));
        Net.playToServer(Click.class, Click.CODEC, DeskPayloads::handleClick);
    }

    /** A freshly rendered page pushed to the open screen. */
    public record Page(DeskWire.View view) {

        public static final StreamCodec<Page> CODEC =
                StreamCodec.of(
                        (buf, payload) -> DeskWire.write(
                                DeskGuiMenu.adaptFor(buf), payload.view()),
                        buf -> new Page(DeskWire.read(DeskGuiMenu.adaptFor(buf))));
    }

    /** One widget activation: the slot inside the page the client rendered. */
    public record Click(String sessionId, int seq, int slot) {

        public static final StreamCodec<Click> CODEC =
                StreamCodec.of(
                        (buf, payload) -> {
                            buf.writeUtf(payload.sessionId(), DeskWire.MAX_SESSION_ID);
                            buf.writeVarInt(payload.seq());
                            buf.writeVarInt(payload.slot());
                        },
                        buf -> {
                            String sessionId = buf.readUtf(DeskWire.MAX_SESSION_ID);
                            int seq = buf.readVarInt();
                            int slot = buf.readVarInt();
                            DeskWire.checkClickBounds(seq, slot);
                            return new Click(sessionId, seq, slot);
                        });
    }

    private static void handleClick(Click payload, ServerPlayer player) {
        if (player.containerMenu instanceof DeskGuiMenu menu) {
            menu.acceptClick(payload.sessionId(), payload.seq(), payload.slot());
        }
    }
}
