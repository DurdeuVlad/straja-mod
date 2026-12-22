package com.dwurdy.straja.adapter.out.persistence;

import com.dwurdy.straja.application.port.out.PlayerStateRepository;
import com.dwurdy.straja.domain.model.GuardState;
import java.util.UUID;

/** straja_players store: UUID → GuardState JSON. */
public class SavedPlayerStateRepository extends JsonBackedStore implements PlayerStateRepository {
    public static final String STORE = "players";

    public SavedPlayerStateRepository(StoreAccess access) {
        super(access, STORE);
    }

    /** Parsed states with the exact text they came from; stale once the text is replaced. */
    private final java.util.Map<String, Parsed> parsed = new java.util.HashMap<>();

    private record Parsed(String raw, GuardState state) {}

    @Override
    public GuardState read(UUID playerId) {
        String key = playerId.toString();
        String raw = store().get(key);
        if (raw == null || raw.isEmpty()) return new GuardState();
        Parsed known = parsed.get(key);
        if (known != null && known.raw().equals(raw)) return copy(known.state());
        try {
            GuardState state = GSON.fromJson(raw, GuardState.class);
            if (state == null) return new GuardState();
            // Gson skips field initializers — collections absent in old saves
            // come back null.
            if (state.specializations == null) state.specializations = new java.util.LinkedHashSet<>();
            if (state.applicationState == null) state.applicationState = "NONE";
            parsed.put(key, new Parsed(raw, copy(state)));
            return state;
        } catch (RuntimeException error) {
            store().put(key + "_corrupt_backup", raw);
            store().remove(key);
            return new GuardState();
        }
    }

    @Override
    public void write(UUID playerId, GuardState state) {
        store().put(playerId.toString(), GSON.toJson(state));
    }

    @Override
    public java.util.Set<UUID> knownIds() {
        java.util.Set<UUID> ids = new java.util.LinkedHashSet<>();
        for (String key : store().keys()) {
            if (key.endsWith("_corrupt_backup")) continue;
            try {
                ids.add(UUID.fromString(key));
            } catch (IllegalArgumentException ignored) {}
        }
        return ids;
    }
}
