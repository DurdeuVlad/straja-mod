package com.dwurdy.straja.config;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * Settings changed by a command. Half a second after a file is saved, NeoForge reads it again on a thread of its own
 * and swaps the result in. A setting changed in just that moment would fall back to its old value, and the next save
 * would write the old value to the file for good. So each change is remembered for a moment and put back if it got lost.
 */
public final class RecentChanges {
    /** NeoForge reads a saved file after half a second; the rest is for a busy machine. */
    static final long KEEP_NANOS = TimeUnit.SECONDS.toNanos(2);

    private static final Map<ModConfigSpec.ConfigValue<?>, Change<?>> CHANGES = new HashMap<>();

    private record Change<T>(ModConfigSpec spec, ModConfigSpec.ConfigValue<T> setting, T value, long nanoTime) {
        /** Returns whether the change was lost and is back. */
        boolean keep() {
            // A change made while the file was swapped can still be in the cache.
            setting.clearCache();
            if (setting.get().equals(value)) return false;
            setting.set(value);
            return true;
        }
    }

    private RecentChanges() {}

    /** Changes a setting without writing the file; the caller saves. */
    static synchronized <T> void set(ModConfigSpec spec, ModConfigSpec.ConfigValue<T> setting, T value) {
        CHANGES.put(setting, new Change<>(spec, setting, value, System.nanoTime()));
        setting.set(value);
    }

    /** Must be registered before every other listener of this event, so that they see the right values. */
    public static void onReload(ModConfigEvent.Reloading event) {
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server == null || !(event.getConfig().getSpec() instanceof ModConfigSpec spec) || !spec.isLoaded()
                || !keep(spec, System.nanoTime())) return;
        // The file may hold the old value too. Only the server thread saves, as the commands do.
        server.execute(() -> {
            if (spec.isLoaded()) spec.save();
        });
    }

    /** Returns whether a change was lost and is back. A change made longer ago than that loses to the file. */
    static synchronized boolean keep(ModConfigSpec spec, long nanoTime) {
        CHANGES.values().removeIf(change -> nanoTime - change.nanoTime() > KEEP_NANOS);
        boolean lost = false;
        for (Change<?> change : CHANGES.values()) {
            if (change.spec() == spec) lost |= change.keep();
        }
        return lost;
    }
}
