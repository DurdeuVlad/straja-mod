package com.dwurdy.straja.adapter.out.persistence;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.NotNull;

/**
 * A SavedData that holds a single CompoundTag payload. The dirty flag is the
 * persistence contract: every mutating repository call goes through
 * {@link #edit()} so restart safety is mechanical.
 */
public final class JsonStore extends SavedData {
    private CompoundTag data = new CompoundTag();
    private final LiveValue live = new LiveValue();

    /** Object form of the payload; {@link #data()} always includes its changes. */
    public LiveValue live() {
        return live;
    }

    public CompoundTag data() {
        live.flush();
        return data;
    }

    /** Returns the mutable payload and marks the store dirty. */
    public CompoundTag edit() {
        live.rawChange();
        setDirty();
        return data;
    }

    public void replace(CompoundTag next) {
        live.rawChange();
        this.data = next == null ? new CompoundTag() : next;
        setDirty();
    }

    @Override
    public @NotNull CompoundTag save(@NotNull CompoundTag tag) {
        tag.put("straja", data());
        return tag;
    }

    public static JsonStore load(CompoundTag tag) {
        JsonStore store = new JsonStore();
        store.data = tag.contains("straja") ? tag.getCompound("straja") : new CompoundTag();
        return store;
    }
}
