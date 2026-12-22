package com.dwurdy.straja.application.service;

import com.dwurdy.straja.application.StrajaContext;
import com.dwurdy.straja.application.port.in.NpcRegistryUseCase;
import com.dwurdy.straja.domain.model.NpcRegistry;
import com.dwurdy.straja.domain.model.Result;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * NPC registry administration: role assignment, naming, skin and removal are
 * persisted here; the entity adapter only reflects them onto live entities.
 * Authorization lives at the command boundary — every caller is behind
 * {@code /straja npc *}, which requires permission level 4 (setup op/console).
 * The {@link NpcRegistryUseCase} view exposes only the read/adopt operations
 * the entity lifecycle events need.
 */
public class NpcAdminService implements NpcRegistryUseCase {
    public static final String RECEPTIONIST = "receptionist";
    public static final String SECRETARY = "secretary";
    public static final String JAILER = "jailer";
    public static final String ARCHIVIST = "archivist";
    public static final String TRAINER = "trainer";
    public static final String RECRUITER = "recruiter";
    public static final String ARMORER = "armorer";
    public static final String INSPECTOR = "inspector";
    public static final String COMMANDER = "comandant";
    public static final String PATRULIER = "patrulier";
    public static final Set<String> KNOWN_ROLES =
            Set.of(RECEPTIONIST, SECRETARY, JAILER, ARCHIVIST, TRAINER, RECRUITER,
                    ARMORER, INSPECTOR, COMMANDER, PATRULIER);
    /** English names of the two role ids that worlds hold in Romanian. */
    private static final Map<String, String> ROLE_NAMES =
            Map.of(COMMANDER, "commander", PATRULIER, "patrol_guard");

    /** What a person types to the saved role id; both names of a role work. */
    public static String roleId(String typed) {
        for (var entry : ROLE_NAMES.entrySet()) {
            if (entry.getValue().equals(typed)) return entry.getKey();
        }
        return typed;
    }

    /** The name of a role as commands and tools show it. */
    public static String roleName(String roleId) {
        return ROLE_NAMES.getOrDefault(roleId, roleId);
    }

    /** Every role name a command accepts, in English. */
    public static List<String> roleNames() {
        return KNOWN_ROLES.stream().map(NpcAdminService::roleName).sorted().toList();
    }

    /**
     * Deterministic order for the six physical officials in the current
     * headquarters layout. Recruiter remains accepted as a legacy alias for
     * old registry records, but is no longer spawned separately: the Trainer
     * is also the admission examiner.
     */
    public static final List<String> ROLE_ORDER =
            List.of(RECEPTIONIST, TRAINER, SECRETARY, ARMORER, COMMANDER, JAILER);

    private final StrajaContext ctx;

    public NpcAdminService(StrajaContext ctx) {
        this.ctx = ctx;
    }

    public Result register(String entityUuid, String typedRole) {
        String role = roleId(typedRole);
        if (!KNOWN_ROLES.contains(role)) return Result.fail("unknown_role");
        NpcRegistry registry = ctx.npcs().read();
        NpcRegistry.Record record = new NpcRegistry.Record();
        record.entityUuid = entityUuid;
        record.role = role;
        record.createdAt = ctx.clock().nowMillis();
        registry.npcs.put(entityUuid, record);
        ctx.npcs().write(registry);
        return Result.pass();
    }

    public Result assignRole(String entityUuid, String typedRole) {
        String role = roleId(typedRole);
        if (!KNOWN_ROLES.contains(role)) return Result.fail("unknown_role");
        NpcRegistry registry = ctx.npcs().read();
        NpcRegistry.Record record = registry.npcs.get(entityUuid);
        if (record == null) {
            record = new NpcRegistry.Record();
            record.entityUuid = entityUuid;
            record.createdAt = ctx.clock().nowMillis();
            registry.npcs.put(entityUuid, record);
        }
        record.role = role;
        ctx.npcs().write(registry);
        return Result.pass();
    }

    public Result setName(String entityUuid, String name) {
        NpcRegistry registry = ctx.npcs().read();
        NpcRegistry.Record record = registry.npcs.get(entityUuid);
        if (record == null) return Result.fail("unknown_npc");
        record.displayName = name;
        ctx.npcs().write(registry);
        return Result.pass();
    }

    public Result setSkin(String entityUuid, String skin) {
        NpcRegistry registry = ctx.npcs().read();
        NpcRegistry.Record record = registry.npcs.get(entityUuid);
        if (record == null) return Result.fail("unknown_npc");
        record.skin = skin;
        ctx.npcs().write(registry);
        return Result.pass();
    }

    /** #248: per-NPC inspector ceiling — junior|veteran|expert. */
    public Result setExpertise(String entityUuid, String expertise) {
        String tag = expertise == null ? "" : expertise.trim().toLowerCase(java.util.Locale.ROOT);
        if (!Set.of("junior", "veteran", "expert").contains(tag)) {
            return Result.fail("expertise_unknown");
        }
        NpcRegistry registry = ctx.npcs().read();
        NpcRegistry.Record record = registry.npcs.get(entityUuid);
        if (record == null) return Result.fail("unknown_npc");
        record.expertise = tag;
        ctx.npcs().write(registry);
        return Result.pass();
    }

    public Result bindStation(String entityUuid, String stationId) {
        if (stationId == null || stationId.isBlank()) return Result.fail("station_required");
        NpcRegistry registry = ctx.npcs().read();
        NpcRegistry.Record record = registry.npcs.get(entityUuid);
        if (record == null) return Result.fail("unknown_npc");
        record.stationId = stationId;
        ctx.npcs().write(registry);
        return Result.pass();
    }

    public Result remove(String entityUuid) {
        NpcRegistry registry = ctx.npcs().read();
        if (registry.npcs.remove(entityUuid) == null) return Result.fail("unknown_npc");
        ctx.npcs().write(registry);
        return Result.pass();
    }

    public List<NpcRegistry.Record> list() {
        return List.copyOf(ctx.npcs().read().npcs.values());
    }

    @Override
    public Registration registration(String entityUuid) {
        NpcRegistry.Record record = ctx.npcs().read().npcs.get(entityUuid);
        if (record == null) return null;
        return new Registration(record.role, record.skin, record.displayName,
                record.stationId == null || record.stationId.isBlank() ? "hq" : record.stationId,
                record.expertise);
    }

    @Override
    public void adopt(String entityUuid, String roleId) {
        if (ctx.npcs().read().npcs.containsKey(entityUuid)) return;
        register(entityUuid, roleId);
    }
}
