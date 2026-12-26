package com.dwurdy.straja.config;

import com.dwurdy.straja.StrajaMod;
import com.electronwill.nightconfig.core.Config;
import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.electronwill.nightconfig.core.file.FileNotFoundAction;
import com.electronwill.nightconfig.core.file.FileWatcher;
import com.electronwill.nightconfig.toml.TomlFormat;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.config.ConfigFileTypeHandler;
import net.minecraftforge.fml.config.ModConfig;

/**
 * Saves the settings and takes in edits of their file while the game runs, in
 * place of what Forge 1.20.1 does. Forge writes the file in place on every
 * {@code ConfigValue.set} and reads it on a thread of its own as soon as it
 * changes. A busy server can read a half written file and put every setting
 * back to its default; an edit can be missed when two writes come close
 * together or when an editor replaces the file. Here a save appears in one
 * step, and an edit is read once nobody has written for a second, on the
 * thread that uses the settings.
 */
final class SettingsFile {
    private final CommentedFileConfig config;
    private final ForgeConfigSpec spec;
    private boolean watched;
    private long seen;
    private long pending;
    /** A save took in an edit that the running game has not got yet. */
    private boolean editWaits;

    private SettingsFile(CommentedFileConfig config, ForgeConfigSpec spec) {
        this.config = config;
        this.spec = spec;
    }

    /** Null when the settings are in no file: a client on somebody else's server, or a test. */
    static SettingsFile of(ModConfig loaded, ForgeConfigSpec spec) {
        return loaded.getConfigData() instanceof CommentedFileConfig file ? new SettingsFile(file, spec) : null;
    }

    Path path() {
        return config.getNioPath();
    }

    /** Looks for an edit; call it once a second. True when one was taken in. */
    boolean check() {
        if (!watched) {
            takeOver();
            return false;
        }
        long time = time();
        boolean edited = time != seen && time == pending && reload() || editWaits;
        editWaits = false;
        pending = time;
        return edited;
    }

    /** Changes settings and saves them. An edit that was not taken in yet comes first, so it is not undone. */
    void write(Map<ForgeConfigSpec.ConfigValue<Object>, Object> values) {
        if (watched && time() != seen && reload()) editWaits = true;
        values.forEach((setting, value) -> {
            var path = setting.getPath();
            // Only the file itself is written on every change; a section inside it is not.
            Config section = config.get(path.subList(0, path.size() - 1));
            section.set(path.get(path.size() - 1), value);
            setting.clearCache();
        });
        Path next = path().resolveSibling(path().getFileName() + ".new");
        try {
            Files.writeString(next, TomlFormat.instance().createWriter().writeToString(config));
            Files.move(next, path(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException notSaved) {
            throw new UncheckedIOException(notSaved);
        }
        seen = time();
    }

    private void takeOver() {
        watched = true;
        seen = pending = time();
        try {
            // Replaces the handler that Forge set for this file.
            FileWatcher.defaultInstance().setWatch(path(), () -> { });
        } catch (IOException notWatched) {
            StrajaMod.LOGGER.warn("Could not take over {} from Forge", path(), notWatched);
        }
    }

    /** When the file was last written; 0 while there is none. */
    private long time() {
        return config.getFile().lastModified();
    }

    private boolean reload() {
        long time = time();
        if (time == 0) return false; // being replaced right now
        seen = time;
        try {
            var edited = TomlFormat.instance().createParser().parse(path(), FileNotFoundAction.THROW_ERROR);
            if (edited.isEmpty()) return false; // emptied by an editor that is not done yet
            if (!spec.isCorrect(edited)) ConfigFileTypeHandler.backUpConfig(config);
            config.load();
            spec.setConfig(config); // repairs bad values
        } catch (RuntimeException unreadable) {
            StrajaMod.LOGGER.warn("{} cannot be read, so the settings stay as they were: {}",
                    path(), unreadable.getMessage());
            return false;
        }
        seen = time();
        return true;
    }
}
