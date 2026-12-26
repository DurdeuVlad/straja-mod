package com.dwurdy.straja.adapter.in;

import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Shared player-facing text components for inbound adapters. */
public final class StrajaText {
    private StrajaText() {
    }

    /**
     * A text the player's own game translates. A player with an older Straja
     * lacks the newest texts and reads the English one instead of its key.
     */
    public static MutableComponent text(String key, Object... args) {
        return Component.translatableWithFallback(key, Language.getInstance().getOrDefault(key, key), args);
    }

    /** Refusal component matching {@code PlayerGateway.refuse}: reason + concrete remedy. */
    public static Component refusal(String reasonKey, String remedyKey, Object... reasonArgs) {
        return text("straja.refusal.format", text(reasonKey, reasonArgs), text(remedyKey));
    }
}
