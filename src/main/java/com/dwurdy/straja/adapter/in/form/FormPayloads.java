package com.dwurdy.straja.adapter.in.form;

import com.dwurdy.straja.compat.StreamCodec;
import com.dwurdy.straja.compat.Net;
import com.dwurdy.straja.application.port.in.FormSessionUseCase;
import com.dwurdy.straja.application.port.in.FormSessionUseCase.Submission;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

/**
 * Serverbound form payloads: the client sends only the opaque session id plus
 * bounded field values — never identity, authorization, or record state.
 * Field text is never logged.
 */
public final class FormPayloads {
    private static final int MAX_SESSION_ID = 128;
    private static final int MAX_FIELDS = FormSessionUseCase.MAX_FIELDS;
    private static final int MAX_FIELD_ID = 32;
    private static final int MAX_VALUE = 2_000;

    private static volatile BiConsumer<ServerPlayer, Submission> submissionConsumer =
            (player, submission) -> {};

    private FormPayloads() {}

    public static void setSubmissionConsumer(BiConsumer<ServerPlayer, Submission> consumer) {
        submissionConsumer = consumer == null ? (player, submission) -> {} : consumer;
    }

    public static void register() {
        Net.playToServer(Submit.class, Submit.CODEC, FormPayloads::handleSubmit);
        Net.playToServer(Cancel.class, Cancel.CODEC, FormPayloads::handleCancel);
    }

    public record Submit(String sessionId, Map<String, String> values) {

        public static final StreamCodec<Submit> CODEC = StreamCodec.of(
                (buf, payload) -> {
                    buf.writeUtf(payload.sessionId(), MAX_SESSION_ID);
                    buf.writeVarInt(payload.values().size());
                    for (Map.Entry<String, String> entry : payload.values().entrySet()) {
                        buf.writeUtf(entry.getKey(), MAX_FIELD_ID);
                        buf.writeUtf(entry.getValue(), MAX_VALUE);
                    }
                },
                buf -> {
                    String sessionId = buf.readUtf(MAX_SESSION_ID);
                    int count = buf.readVarInt();
                    if (count < 0 || count > MAX_FIELDS) {
                        throw new IllegalArgumentException(
                                "form field count out of bounds: " + count);
                    }
                    Map<String, String> values = new LinkedHashMap<>();
                    for (int i = 0; i < count; i++) {
                        values.put(buf.readUtf(MAX_FIELD_ID), buf.readUtf(MAX_VALUE));
                    }
                    return new Submit(sessionId, values);
                });
    }

    public record Cancel(String sessionId) {

        public static final StreamCodec<Cancel> CODEC = StreamCodec.of(
                (buf, payload) -> buf.writeUtf(payload.sessionId(), MAX_SESSION_ID),
                buf -> new Cancel(buf.readUtf(MAX_SESSION_ID)));
    }

    private static void handleSubmit(Submit payload, ServerPlayer player) {
        var submission = FormSessionBridge.consume(
                player.getUUID(), payload.sessionId(), payload.values());
        submission.ifPresent(s -> {
            // Close first: handling the answer may open the next form.
            player.closeContainer();
            submissionConsumer.accept(player, s);
        });
        if (submission.isEmpty()) {
            player.sendSystemMessage(com.dwurdy.straja.adapter.in.StrajaText.refusal(
                    "straja.form.invalid", "straja.remedy.retry"));
        }
    }

    private static void handleCancel(Cancel payload, ServerPlayer player) {
        FormSessionBridge.cancelSession(player.getUUID(), payload.sessionId());
    }
}
