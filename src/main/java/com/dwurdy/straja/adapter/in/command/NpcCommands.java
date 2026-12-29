package com.dwurdy.straja.adapter.in.command;

import static com.dwurdy.straja.adapter.in.StrajaText.refusal;

import com.dwurdy.straja.adapter.in.npc.StrajaNpcEntity;
import com.dwurdy.straja.bootstrap.StrajaRuntime;
import com.dwurdy.straja.bootstrap.NpcPresentationRuntime;
import com.dwurdy.straja.domain.model.NpcRegistry;
import com.dwurdy.straja.domain.model.NpcProviderId;
import com.dwurdy.straja.domain.model.SetupData;
import com.dwurdy.straja.domain.model.StandingSpots;
import com.dwurdy.straja.domain.model.Tr;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.Level;

/**
 * /straja npc * — console/RCON-safe NPC administration. The persistent NPC
 * registry is the source of truth: admin operations always update the record
 * and are reflected onto the live entity only when it is loaded. This keeps
 * every operation usable from the dedicated server console even when the
 * entity's chunk is not ticking.
 */
final class NpcCommands {
    private NpcCommands() {}

    // Short skin names resolve under Straja's NPC textures, not the minecraft namespace.
    static String skinName(CommandContext<CommandSourceStack> ctx) {
        var nodes = ctx.getNodes();
        return nodes.get(nodes.size() - 1).getRange().get(ctx.getInput());
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> roleArgument() {
        return Commands.argument("role", StringArgumentType.word())
                .suggests((ctx, builder) -> net.minecraft.commands.SharedSuggestionProvider.suggest(
                        com.dwurdy.straja.application.service.NpcAdminService.roleNames(), builder));
    }

    static LiteralArgumentBuilder<CommandSourceStack> build() {
        var npc = StrajaCommands.adminOnly(Commands.literal("npc"));

        npc.then(Commands.literal("provider")
                .then(Commands.literal("status").executes(ctx -> providerStatus(ctx)))
                .then(Commands.literal("recover").executes(ctx -> providerRecover(ctx)))
                .then(Commands.literal("migrate")
                        .then(Commands.argument("provider", StringArgumentType.word())
                                .executes(ctx -> providerMigrate(ctx,
                                        StringArgumentType.getString(ctx, "provider"))))));

        npc.then(Commands.literal("list").executes(ctx -> {
            var runtime = StrajaRuntime.get();
            if (runtime == null) return 0;
            var records = runtime.npcs().list();
            if (records.isEmpty()) {
                ctx.getSource().sendSystemMessage(Component.literal(Tr.t("No Straja NPC registered.")));
                return 1;
            }
            for (var record : records) {
                String displayName = record.displayName == null ? "" : record.displayName;
                String skin = record.skin == null ? "" : record.skin;
                ctx.getSource().sendSystemMessage(Component.literal(
                        Tr.t("%s | role: %s%s%s", record.entityUuid, (record.role == null ? ""
                                        : com.dwurdy.straja.application.service.NpcAdminService.roleName(record.role)),
                                (displayName.isEmpty() ? "" : Tr.t(" | name: %s", displayName)),
                                (skin.isEmpty() ? "" : " | skin: " + skin))));
            }
            return 1;
        }));

        npc.then(Commands.literal("spawn")
                .then(roleArgument()
                        .executes(ctx -> spawn(ctx, ctx.getSource().getPosition()))
                        .then(Commands.argument("pos", Vec3Argument.vec3())
                                .executes(ctx -> spawn(ctx, Vec3Argument.getVec3(ctx, "pos"))))));

        npc.then(Commands.literal("assign")
                .then(Commands.argument("npc", StringArgumentType.word())
                        .then(roleArgument()
                                .executes(ctx -> {
                                    String role = com.dwurdy.straja.application.service.NpcAdminService
                .roleId(StringArgumentType.getString(ctx, "role"));
                                    var runtime = StrajaRuntime.get();
                                    if (runtime == null) return 0;
                                    var record = record(ctx, runtime);
                                    if (record == null) return 0;
                                    var result = runtime.npcs().assignRole(record.entityUuid, role);
                                    if (!result.ok()) {
                                        ctx.getSource().sendFailure(refusal("straja.npc.role_unknown", "straja.remedy.fix_retry", role));
                                        return 0;
                                    }
                                    var entity = loaded(ctx, record.entityUuid);
                                    if (entity != null) entity.setRoleId(role);
                                    ctx.getSource().sendSystemMessage(Component.literal(
                                            Tr.t("NPC %s has the role %s.", record.entityUuid,
                                                    com.dwurdy.straja.application.service.NpcAdminService.roleName(role))));
                                    return 1;
                                }))));

        npc.then(Commands.literal("expertise")
                .then(Commands.argument("npc", StringArgumentType.word())
                .then(Commands.argument("level", StringArgumentType.word())
                        .executes(ctx -> {
                            String level = StringArgumentType.getString(ctx, "level");
                            var runtime = StrajaRuntime.get();
                            if (runtime == null) return 0;
                            var record = record(ctx, runtime);
                            if (record == null) return 0;
                            var result = runtime.npcs().setExpertise(record.entityUuid, level);
                            if (!result.ok()) {
                                ctx.getSource().sendFailure(refusal(
                                        "straja.npc.expertise_unknown",
                                        "straja.remedy.fix_retry", level));
                                return 0;
                            }
                            ctx.getSource().sendSystemMessage(Component.literal(
                                    Tr.t("NPC %s now has the expertise %s.", record.entityUuid, level)));
                            return 1;
                        }))));

        npc.then(Commands.literal("bind-custom")
                .then(Commands.argument("host", StringArgumentType.word())
                        .then(roleArgument()
                                .executes(ctx -> bindCustom(ctx, "hq"))
                                .then(Commands.argument("station", StringArgumentType.word())
                                        .executes(ctx -> bindCustom(ctx,
                                                StringArgumentType.getString(ctx, "station")))))));

        npc.then(Commands.literal("bind-desk")
                .then(Commands.argument("host", StringArgumentType.word())
                        .then(roleArgument()
                                .executes(ctx -> bindDesk(ctx, "hq"))
                                .then(Commands.argument("station", StringArgumentType.word())
                                        .executes(ctx -> bindDesk(ctx,
                                                StringArgumentType.getString(ctx, "station")))))));

        npc.then(Commands.literal("set-name")
                .then(Commands.argument("npc", StringArgumentType.word())
                        .then(Commands.argument("name", StringArgumentType.greedyString())
                                .executes(ctx -> {
                                    var runtime = StrajaRuntime.get();
                                    if (runtime == null) return 0;
                                    var record = record(ctx, runtime);
                                    if (record == null) return 0;
                                    String name = StringArgumentType.getString(ctx, "name");
                                    runtime.npcs().setName(record.entityUuid, name);
                                    var entity = loaded(ctx, record.entityUuid);
                                    if (entity != null) entity.setCustomName(Component.literal(name));
                                    ctx.getSource().sendSystemMessage(Component.literal(Tr.t("The name was saved.")));
                                    return 1;
                                }))));

        npc.then(Commands.literal("set-skin")
                .then(Commands.argument("npc", StringArgumentType.word())
                        .then(Commands.argument("skin", net.minecraft.commands.arguments.ResourceLocationArgument.id())
                                .executes(ctx -> {
                                    var runtime = StrajaRuntime.get();
                                    if (runtime == null) return 0;
                                    var record = record(ctx, runtime);
                                    if (record == null) return 0;
                                    String skin = skinName(ctx);
                                    runtime.npcs().setSkin(record.entityUuid, skin);
                                    var entity = loaded(ctx, record.entityUuid);
                                    if (entity != null) entity.setSkin(skin);
                                    ctx.getSource().sendSystemMessage(Component.literal(Tr.t("Skin saved: %s",
                                            skin)));
                                    return 1;
                                }))));

        npc.then(Commands.literal("remove")
                .then(Commands.argument("npc", StringArgumentType.word())
                        .executes(ctx -> {
                            var runtime = StrajaRuntime.get();
                            if (runtime == null) return 0;
                            var record = record(ctx, runtime);
                            if (record == null) return 0;
                            runtime.npcs().remove(record.entityUuid);
                            var entity = loaded(ctx, record.entityUuid);
                            if (entity != null) entity.discard();
                            ctx.getSource().sendSystemMessage(Component.literal(Tr.t("NPC removed.")));
                            return 1;
                        })));

        return npc;
    }

    private static int providerStatus(CommandContext<CommandSourceStack> ctx) {
        try {
            var state = NpcPresentationRuntime.require();
            var providers = state.providers();
            ctx.getSource().sendSystemMessage(Component.literal(
                    "NPC provider mode=" + state.activeProvider().value()
                            + " debug-text-enabled=" + state.debugTextEnabled()
                            + " customnpcs-available=" + providers.available(NpcProviderId.CUSTOM_NPCS)
                            + " desk-menu-available=" + providers.available(NpcProviderId.DESK_MENU)
                            + " debug-text-available=" + providers.available(NpcProviderId.DEBUG_TEXT)));
            for (var entry : state.lifecycle().bindings().values()) {
                var inspection = state.lifecycle().inspect(entry.bindingId());
                ctx.getSource().sendSystemMessage(Component.literal(
                        "  " + entry.bindingId() + " | provider=" + entry.providerId().value()
                                + " | profile=" + entry.surfaceProfileId().value()
                                + " | host=" + entry.hostEntityUuid()
                                + " | state=" + inspection.state()
                                + (inspection.pendingOperation() == null
                                        ? "" : " | pending=" + inspection.pendingOperation())));
            }
            return 1;
        } catch (IllegalStateException error) {
            ctx.getSource().sendFailure(refusal(
                    "straja.cmd.failed", "straja.remedy.retry", error.getMessage()));
            return 0;
        }
    }

    private static int providerRecover(CommandContext<CommandSourceStack> ctx) {
        try {
            var report = NpcPresentationRuntime.require().migration().recover();
            int failures = 0;
            for (var item : report.items()) {
                if (item.result().status() != com.dwurdy.straja.domain.model.NpcProviderResult.Status.ACCEPTED) {
                    failures++;
                }
                ctx.getSource().sendSystemMessage(Component.literal(
                        item.bindingId() + " -> " + item.result().status() + " " + item.result().message()));
            }
            return failures == 0 ? 1 : 0;
        } catch (IllegalStateException error) {
            ctx.getSource().sendFailure(refusal(
                    "straja.cmd.failed", "straja.remedy.retry", error.getMessage()));
            return 0;
        }
    }

    private static int providerMigrate(
            CommandContext<CommandSourceStack> ctx, String rawProvider) {
        NpcProviderId target;
        try {
            target = NpcProviderId.of(rawProvider);
        } catch (IllegalArgumentException error) {
            ctx.getSource().sendFailure(refusal("straja.npc.provider_unknown", "straja.remedy.fix_retry"));
            return 0;
        }
        try {
            var state = NpcPresentationRuntime.require();
            if (target.equals(NpcProviderId.DEBUG_TEXT) && !state.debugTextEnabled()) {
                ctx.getSource().sendFailure(refusal(
                        "straja.npc.debug_gated", "straja.remedy.ask_commissioner"));
                return 0;
            }
            var result = state.migration().migrate(target, ctx.getSource().getTextName());
            ctx.getSource().sendSystemMessage(Component.literal(
                    "NPC provider migration: " + result.result().status()
                            + " — " + result.result().message()));
            if (!result.rollback().isEmpty()) {
                ctx.getSource().sendFailure(refusal(
                        "straja.npc.migration_rollback", "straja.remedy.retry"));
            }
            return result.result().status() == com.dwurdy.straja.domain.model.NpcProviderResult.Status.ACCEPTED
                    ? 1 : 0;
        } catch (IllegalStateException | IllegalArgumentException error) {
            ctx.getSource().sendFailure(refusal(
                    "straja.cmd.failed", "straja.remedy.retry", error.getMessage()));
            return 0;
        }
    }

    private static int spawn(CommandContext<CommandSourceStack> ctx, Vec3 pos) {
        String role = com.dwurdy.straja.application.service.NpcAdminService
                .roleId(StringArgumentType.getString(ctx, "role"));
        var runtime = StrajaRuntime.get();
        if (runtime == null) return 0;
        if (!com.dwurdy.straja.application.service.NpcAdminService.KNOWN_ROLES.contains(role)) {
            ctx.getSource().sendFailure(refusal("straja.npc.role_unknown_valid", "straja.remedy.fix_retry", role,
                    String.join(", ", com.dwurdy.straja.application.service.NpcAdminService.roleNames())));
            return 0;
        }
        var level = ctx.getSource().getLevel();
        var entity = spawnRoleEntity(runtime, level, role, pos);
        ctx.getSource().sendSystemMessage(Component.literal(
                Tr.t("NPC %s created: %s at %s, %s, %s",
                com.dwurdy.straja.application.service.NpcAdminService.roleName(role), entity.getStringUUID(), (int) pos.x, (int) pos.y,
                        (int) pos.z)));
        return 1;
    }

    private static int bindCustom(CommandContext<CommandSourceStack> ctx, String station) {
        String host = StringArgumentType.getString(ctx, "host");
        String role = com.dwurdy.straja.application.service.NpcAdminService
                .roleId(StringArgumentType.getString(ctx, "role"));
        CommandSourceStack source = ctx.getSource();
        String playerUuid = source.getEntity() instanceof net.minecraft.server.level.ServerPlayer player
                ? player.getUUID().toString() : "";
        String actorId = NpcProvisioningActorIdentity.fromSource(source.getTextName(), playerUuid);
        var result = NpcPresentationRuntime.bindCustomNpc(host, role, station, actorId);
        if (result.status() != com.dwurdy.straja.domain.model.NpcProviderResult.Status.ACCEPTED) {
            ctx.getSource().sendFailure(refusal("straja.npc.binding_failed",
                    "straja.remedy.retry", result.code() + " — " + result.message()));
            return 0;
        }
        ctx.getSource().sendSystemMessage(Component.literal(
                "CustomNPCs NPC bound to the Straja "
                        + com.dwurdy.straja.application.service.NpcAdminService.roleName(role) + " admission surface."));
        return 1;
    }

    /**
     * Binds any loaded non-player entity (villagers included) to the
     * desk-menu provider — the canonical equivalent of bind-custom for
     * hosts that have no provider GUI of their own.
     */
    private static int bindDesk(CommandContext<CommandSourceStack> ctx, String station) {
        String host = StringArgumentType.getString(ctx, "host");
        String role = com.dwurdy.straja.application.service.NpcAdminService
                .roleId(StringArgumentType.getString(ctx, "role"));
        CommandSourceStack source = ctx.getSource();
        String playerUuid = source.getEntity() instanceof net.minecraft.server.level.ServerPlayer player
                ? player.getUUID().toString() : "";
        String actorId = NpcProvisioningActorIdentity.fromSource(source.getTextName(), playerUuid);
        var result = NpcPresentationRuntime.bindDeskNpc(host, role, station, actorId);
        if (result.status() != com.dwurdy.straja.domain.model.NpcProviderResult.Status.ACCEPTED) {
            ctx.getSource().sendFailure(refusal("straja.npc.binding_failed",
                    "straja.remedy.retry", result.code() + " — " + result.message()));
            return 0;
        }
        ctx.getSource().sendSystemMessage(Component.literal(
                "NPC bound to the Straja "
                        + com.dwurdy.straja.application.service.NpcAdminService.roleName(role) + " desk-menu surface."));
        return 1;
    }

    /**
     * Guided setup: spawns every missing physical role at its configured HQ
     * location. It refuses to partially spawn a set when one of those locations
     * is missing, because a row beside the executor would silently violate the
     * four-NPC building layout.
     */
    static int spawnMissing(CommandContext<CommandSourceStack> ctx) {
        var runtime = StrajaRuntime.get();
        if (runtime == null) return 0;
        var missing = com.dwurdy.straja.domain.model.SetupChecklist.missingNpcRoles(
                runtime.context().npcs().read(),
                com.dwurdy.straja.application.service.NpcAdminService.ROLE_ORDER);
        if (missing.isEmpty()) {
            ctx.getSource().sendSystemMessage(refusal("straja.npc.all_registered", "straja.remedy.fix_retry"));
            return 1;
        }
        var setup = runtime.context().setup().read();
        var missingLocations = new java.util.ArrayList<String>();
        var roleLocations = new java.util.LinkedHashMap<String, SetupData.Location>();
        var roleLevels = new java.util.LinkedHashMap<String, net.minecraft.server.level.ServerLevel>();
        for (String role : missing) {
            String locationKey = SetupData.npcLocationKey(role);
            var location = setup.location(locationKey);
            if (location == null) {
                missingLocations.add(com.dwurdy.straja.application.service.NpcAdminService.roleName(role)
                        + " (" + locationKey + ")");
            } else {
                roleLocations.put(role, location);
                String dimensionName = location.dimension == null ? "" : location.dimension;
                ResourceLocation dimensionId = ResourceLocation.tryParse(dimensionName);
                if (dimensionId == null) {
                    missingLocations.add(Tr.t("%s (invalid dimension: %s)",
                            com.dwurdy.straja.application.service.NpcAdminService.roleName(role), dimensionName));
                } else {
                    ResourceKey<Level> dimensionKey = ResourceKey.create(
                            net.minecraft.core.registries.Registries.DIMENSION, dimensionId);
                    var level = ctx.getSource().getServer().getLevel(dimensionKey);
                    if (level == null) {
                        missingLocations.add(Tr.t("%s (dimension not loaded: %s)",
                                com.dwurdy.straja.application.service.NpcAdminService.roleName(role), dimensionName));
                    } else {
                        roleLevels.put(role, level);
                    }
                }
            }
        }
        if (!missingLocations.isEmpty()) {
            ctx.getSource().sendFailure(refusal("straja.npc.locations_missing", "straja.remedy.fix_retry", String.join(", ", missingLocations)));
            return 0;
        }
        for (String role : missing) {
            var location = roleLocations.get(role);
            var level = roleLevels.get(role);
            var origin = new StandingSpots.Spot((int) Math.floor(location.x), (int) Math.floor(location.y),
                    (int) Math.floor(location.z));
            var center = new Vec3(origin.x() + 0.5, origin.y(), origin.z() + 0.5);
            long sharing = roleLocations.values().stream().filter(other -> other.x == location.x
                    && other.y == location.y && other.z == location.z
                    && java.util.Objects.equals(other.dimension, location.dimension)).count();
            var others = level.getEntitiesOfClass(StrajaNpcEntity.class,
                    new net.minecraft.world.phys.AABB(center, center).inflate(8));
            var pos = center;
            // One location for several officials: they stand around it instead of inside each other.
            // The Jailer never blocks the spot where released prisoners arrive.
            if (sharing > 1 || "jailer".equals(role) || others.stream().anyMatch(npc -> npc.distanceToSqr(center) < 1)) {
                var taken = others.stream().map(npc -> new StandingSpots.Spot(npc.getBlockX(), npc.getBlockY(),
                        npc.getBlockZ())).toList();
                var free = StandingSpots.around(origin, 1, taken, spot -> canStand(level, spot));
                if (!free.isEmpty()) {
                    var spot = free.get(0);
                    pos = new Vec3(spot.x() + 0.5, spot.y(), spot.z() + 0.5);
                }
            }
            var entity = spawnRoleEntity(runtime, level, role, pos);
            entity.face(pos.equals(center) ? ctx.getSource().getPosition() : center);
            ctx.getSource().sendSystemMessage(Component.literal(
                    Tr.t("NPC %s created at %s, %s, %s",
                            com.dwurdy.straja.application.service.NpcAdminService.roleName(role), (int) Math.floor(pos.x), (int) Math.floor(pos.y),
                            (int) Math.floor(pos.z))));
        }
        ctx.getSource().sendSystemMessage(Component.literal(
                Tr.t("%s NPCs spawned at the configured headquarters locations.", missing.size())));
        return 1;
    }

    private static boolean canStand(net.minecraft.server.level.ServerLevel level, StandingSpots.Spot spot) {
        var feet = new net.minecraft.core.BlockPos(spot.x(), spot.y(), spot.z());
        var floor = level.getBlockState(feet.below());
        return floor.isFaceSturdy(level, feet.below(), net.minecraft.core.Direction.UP)
                && passable(level, feet) && passable(level, feet.above());
    }

    private static boolean passable(net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty() && state.getFluidState().isEmpty();
    }

    private static StrajaNpcEntity spawnRoleEntity(StrajaRuntime runtime,
            net.minecraft.server.level.ServerLevel level, String role, Vec3 pos) {
        var entity = StrajaNpcEntity.spawn(level, pos.x, pos.y, pos.z, role, null, null);
        runtime.npcs().register(entity.getStringUUID(), role);
        return entity;
    }

    /** Resolves the "npc" argument to a registry record (uuid or display name). */
    private static NpcRegistry.Record record(CommandContext<CommandSourceStack> ctx, StrajaRuntime runtime) {
        String key = StringArgumentType.getString(ctx, "npc");
        var registry = runtime.context().npcs().read();
        var record = registry.npcs.get(key);
        if (record == null) {
            for (var candidate : registry.npcs.values()) {
                if (key.equalsIgnoreCase(candidate.displayName)) {
                    record = candidate;
                    break;
                }
            }
        }
        if (record == null) {
            ctx.getSource().sendFailure(refusal("straja.npc.npc_unknown", "straja.remedy.fix_retry", key));
        }
        return record;
    }

    /** Returns the live entity when its chunk is loaded, else null. */
    private static StrajaNpcEntity loaded(CommandContext<CommandSourceStack> ctx, String entityUuid) {
        try {
            var uuid = java.util.UUID.fromString(entityUuid);
            for (var level : ctx.getSource().getServer().getAllLevels()) {
                var entity = level.getEntity(uuid);
                if (entity instanceof StrajaNpcEntity npc) return npc;
            }
            return null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
