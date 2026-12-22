package com.dwurdy.straja.support;

import com.dwurdy.straja.adapter.out.persistence.KeyValueStore;
import com.dwurdy.straja.adapter.out.persistence.LiveValue;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** In-memory KeyValueStore for unit tests — no Minecraft classes. */
public final class MemoryStore implements KeyValueStore {
    private final Map<String, String> data = new LinkedHashMap<>();

    private final LiveValue live = new LiveValue();

    @Override public String get(String key) { live.flush(); return data.get(key); }
    @Override public void put(String key, String value) { live.rawChange(); data.put(key, value); }
    @Override public void remove(String key) { live.rawChange(); data.remove(key); }
    @Override public Set<String> keys() { live.flush(); return data.keySet(); }
    @Override public void markChanged() {}
    @Override public LiveValue live() { return live; }
    /** The text a world save would hold. Changes to it are read back, like an edited save. */
    public Map<String, String> raw() { live.rawChange(); return data; }
}
