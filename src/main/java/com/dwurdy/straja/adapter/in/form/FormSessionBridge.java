package com.dwurdy.straja.adapter.in.form;

import net.minecraftforge.network.NetworkHooks;
import com.dwurdy.straja.adapter.in.PlayerLanguage;
import com.dwurdy.straja.application.port.in.FormSessionUseCase;
import com.dwurdy.straja.compat.Net;
import com.dwurdy.straja.domain.model.Tr;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;

/**
 * Adapter bridge between the Forge menu/payload transport and the inbound
 * form-session port. Configured once at bootstrap; depends only on the port.
 */
public final class FormSessionBridge {
    private static volatile FormSessionUseCase sessions;

    private FormSessionBridge() {}

    public static void install(FormSessionUseCase useCase) {
        sessions = useCase;
    }

    public static void clear() {
        sessions = null;
    }

    public static Optional<FormSessionUseCase.View> open(
            ServerPlayer player, FormSessionUseCase.Request request) {
        FormSessionUseCase port = sessions;
        if (player == null || port == null || !Net.hasChannel(player)) return Optional.empty();
        Optional<FormSessionUseCase.View> view = port.open(player.getUUID(),
                PlayerLanguage.build(player, () -> inOwnLanguage(request)));
        if (view.isEmpty()) return Optional.empty();
        NetworkHooks.openScreen(player, new SimpleMenuProvider(
                        (id, inv, p) -> new StrajaFormMenu(id, inv, view.get()),
                        StrajaFormMenu.textComponent(view.get().title())),
                buf -> StrajaFormMenu.writeView(buf, view.get()));
        if (!(player.containerMenu instanceof StrajaFormMenu)) {
            port.cancel(player.getUUID(), view.get().sessionId());
            return Optional.empty();
        }
        return view;
    }

    /** The callers build a form in the server's language; its fixed texts follow the player. */
    private static FormSessionUseCase.Request inOwnLanguage(FormSessionUseCase.Request form) {
        if (form == null || form.fields() == null) return form;
        return new FormSessionUseCase.Request(form.action(), form.recordId(),
                Tr.data(form.title()), Tr.data(form.prompt()),
                form.fields().stream().map(field -> new FormSessionUseCase.Field(field.id(),
                        Tr.data(field.label()), field.maxLength(), field.multiline(),
                        field.required(), field.prefill())).toList());
    }

    public static Optional<FormSessionUseCase.Submission> consume(
            UUID owner, String sessionId, Map<String, String> values) {
        FormSessionUseCase port = sessions;
        if (port == null) return Optional.empty();
        return port.submit(owner, sessionId, values);
    }

    public static boolean cancelSession(UUID owner, String sessionId) {
        FormSessionUseCase port = sessions;
        return port != null && port.cancel(owner, sessionId);
    }
}
