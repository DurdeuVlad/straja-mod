package com.dwurdy.straja.application.service;

import com.dwurdy.straja.domain.model.StrajaPolicies;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Brings changed settings into the running game. Services keep one
 * {@link StrajaPolicies} for the whole session, so a new value has to be put
 * into that object instead of replacing it.
 */
final class PolicyRefresh {
    /**
     * Who is in charge, and what guards the server, is read once at start: a
     * slip in the file must not hand over the server while people play.
     */
    static final Set<String> READ_AT_START = Set.of(
            "commissionerName", "commissionerUuid", "requireUuid", "allowNameFallback", "environment",
            "npcProviderMode", "npcDebugTextEnabled", "discordWebhookUrl",
            "requireRealCoinProviderOutsideLocal", "requireCommissionerUuidOutsideLocal",
            "requireDebugDisabledOutsideLocal", "debugEnabled", "debugLocalOnly", "debugRevealQuizAnswers",
            "debugAllowGrantRank", "debugAllowCommissionerOverride", "testCommandsEnabled");

    private PolicyRefresh() {}

    /**
     * Copies what differs between {@code configured} (the settings as they were)
     * and {@code fresh} (as they are now) into both {@code live} and
     * {@code configured}. Untouched fields keep whatever the game made of them.
     */
    static void apply(StrajaPolicies live, StrajaPolicies configured, StrajaPolicies fresh) {
        for (Field field : StrajaPolicies.class.getFields()) {
            int modifiers = field.getModifiers();
            if (Modifier.isStatic(modifiers) || READ_AT_START.contains(field.getName())) continue;
            try {
                Object now = field.get(fresh);
                if (Objects.equals(now, field.get(configured))) continue;
                put(field, live, now);
                put(field, configured, now);
            } catch (IllegalAccessException impossible) {
                throw new IllegalStateException(field.getName(), impossible);
            }
        }
    }

    /** Collections change in place, for the adapters that hold on to them. */
    @SuppressWarnings("unchecked")
    private static void put(Field field, StrajaPolicies target, Object value) throws IllegalAccessException {
        Object current = field.get(target);
        if (current instanceof Map<?, ?> map && value instanceof Map<?, ?> next) {
            var changed = (Map<Object, Object>) map;
            changed.clear();
            changed.putAll(next);
        } else if (current instanceof Collection<?> list && value instanceof Collection<?> next) {
            var changed = (Collection<Object>) list;
            changed.clear();
            changed.addAll(next);
        } else {
            field.set(target, value);
        }
    }
}
