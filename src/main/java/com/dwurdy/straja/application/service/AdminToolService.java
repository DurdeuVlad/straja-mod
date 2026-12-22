package com.dwurdy.straja.application.service;

import com.dwurdy.straja.application.StrajaContext;
import com.dwurdy.straja.application.port.in.AdminToolsUseCase;
import com.dwurdy.straja.application.port.out.PlayerGateway;
import com.dwurdy.straja.domain.model.AdminToolStore;
import com.dwurdy.straja.domain.model.ItemSpec;
import com.dwurdy.straja.domain.model.NpcRegistry;
import com.dwurdy.straja.domain.model.SetupChecklist;
import com.dwurdy.straja.domain.model.SetupData;
import com.dwurdy.straja.domain.model.Tr;
import java.util.ArrayList;
import java.util.List;
import com.dwurdy.straja.domain.model.Text;

/**
 * Physical admin tools (AT-001..006): one item per verb for an authorized
 * holder (Comisar or op). Every entry point re-checks authority and pending
 * state; the item itself is never trusted. Mutations delegate to the same
 * service calls the commands use — the tool adds no new capability.
 */
public class AdminToolService implements AdminToolsUseCase {

    private static final List<String> KIT = List.of(
            "straja:npc_wand", "straja:patrol_wand", "straja:survey_rod",
            "straja:npc_cloner", "straja:prison_marker", "straja:room_marker");

    private final StrajaContext ctx;
    private final PlayerService players;
    private final NpcAdminService npcs;
    private final GuardService guards;
    private final PrisonService prison;

    public AdminToolService(StrajaContext ctx, PlayerService players, NpcAdminService npcs,
                            GuardService guards, PrisonService prison) {
        this.ctx = ctx;
        this.players = players;
        this.npcs = npcs;
        this.guards = guards;
        this.prison = prison;
    }

    // ---------------------------------------------------------------- gate & state

    @Override
    public boolean isToolHolder(PlayerGateway player) {
        return player != null && (players.isCommissioner(player) || player.isOp());
    }

    private boolean gate(PlayerGateway player) {
        if (isToolHolder(player)) return true;
        if (player != null) {
            player.refuse("straja.admintool.commissioner_only", "straja.remedy.ask_commissioner");
        }
        return false;
    }

    private static String key(PlayerGateway player) {
        return player.uuid() == null ? "" : player.uuid().toString();
    }

    private AdminToolStore.HolderState state(AdminToolStore store, PlayerGateway player) {
        return store.holders.computeIfAbsent(key(player), k -> new AdminToolStore.HolderState());
    }

    @Override
    public void giveToolKit(PlayerGateway player) {
        if (!gate(player)) return;
        for (String id : KIT) {
            player.give(ItemSpec.of(id, 1));
        }
        player.tell(Tr.t("Admin tool kit received: the NPC wand, the patrol wand, the survey rod, the cloner "
                + "and the cell/room markers."));
    }

    @Override
    public void clearState(PlayerGateway player) {
        AdminToolStore store = ctx.adminTools().read();
        if (store.holders.remove(key(player)) != null) {
            ctx.adminTools().write(store);
        }
    }

    // ---------------------------------------------------------------- AT-002 NPC Wand

    @Override
    public Menu npcWandMenu(PlayerGateway player, String entityUuid,
                            boolean bindable, boolean strajaNative) {
        if (!gate(player)) return null;
        NpcRegistry.Record record = recordOf(entityUuid);
        if (record == null) {
            // Binding a role onto an existing entity is the whole point of
            // the wand on foreign NPCs — the record keys on the entity UUID
            // and never touches appearance. Players stay refused.
            if (!bindable) {
                player.refuse("straja.admintool.wand_npc", "straja.remedy.fix_retry");
                return null;
            }
            var bind = new ArrayList<MenuAction>();
            for (String role : NpcAdminService.ROLE_ORDER) {
                bind.add(new MenuAction(Tr.t("Role: %s", NpcAdminService.roleName(role)),
                        "tool-npc-assign:" + entityUuid + "-" + role));
            }
            return new Menu(Tr.t("%sUnregistered entity: attach a role (its look does not change):",
                    Text.STRAJA_PREFIX), List.copyOf(bind));
        }
        var actions = new ArrayList<MenuAction>();
        for (String role : NpcAdminService.ROLE_ORDER) {
            actions.add(new MenuAction(Tr.t("Role: %s", NpcAdminService.roleName(role)),
                    "tool-npc-assign:" + entityUuid + "-" + role));
        }
        if (strajaNative) {
            // Name/skin records only reflect onto StrajaNpcEntity on join —
            // for a bound foreign entity they would be dead options.
            actions.add(new MenuAction(Tr.t("Rename"), "tool-npc-rename:" + entityUuid));
            actions.add(new MenuAction(Tr.t("New skin"), "tool-npc-skin:" + entityUuid));
        }
        actions.add(new MenuAction(strajaNative ? Tr.t("Remove NPC") : Tr.t("Detach role"),
                "tool-npc-remove:" + entityUuid));
        actions.add(new MenuAction(Tr.t("Registry entry"), "tool-npc-record:" + entityUuid));
        String name = record.displayName == null || record.displayName.isEmpty()
                ? entityUuid : record.displayName;
        return new Menu(Tr.t("%sNPC %s (role: %s):", Text.STRAJA_PREFIX, name,
                (record.role == null ? "—" : NpcAdminService.roleName(record.role))), List.copyOf(actions));
    }

    @Override
    public void npcAssign(PlayerGateway player, String entityUuid, String role) {
        // Bind and rebind converge: assignRole creates the record when the
        // entity is not registered yet, so a first wand bind needs no prior
        // command.
        if (!gate(player)) return;
        if (npcs.assignRole(entityUuid, role).ok()) {
            player.tell(Tr.t("NPC %s now has the role %s.", entityUuid,
                    NpcAdminService.roleName(NpcAdminService.roleId(role))));
        } else {
            player.refuse("straja.npc.role_unknown_valid", "straja.remedy.fix_retry", role,
                    String.join(", ", NpcAdminService.roleNames()));
        }
    }

    @Override
    public void npcRename(PlayerGateway player, String entityUuid, String name) {
        if (!gate(player) || !requireRecord(player, entityUuid)) return;
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty() || trimmed.length() > 80) {
            player.refuse("straja.admintool.name_len", "straja.remedy.fix_retry");
            return;
        }
        npcs.setName(entityUuid, trimmed);
        player.tell(Tr.t("The name was saved: %s", trimmed));
    }

    @Override
    public void npcSetSkin(PlayerGateway player, String entityUuid, String skin) {
        if (!gate(player) || !requireRecord(player, entityUuid)) return;
        String trimmed = skin == null ? "" : skin.trim();
        if (trimmed.isEmpty() || trimmed.length() > 80) {
            player.refuse("straja.admintool.skin_len", "straja.remedy.fix_retry");
            return;
        }
        npcs.setSkin(entityUuid, trimmed);
        player.tell(Tr.t("Skin saved: %s", trimmed));
    }

    @Override
    public void npcRemove(PlayerGateway player, String entityUuid) {
        if (!gate(player) || !requireRecord(player, entityUuid)) return;
        npcs.remove(entityUuid);
        player.tell(Tr.t("NPC %s was removed from the registry.", entityUuid));
    }

    @Override
    public void npcShowRecord(PlayerGateway player, String entityUuid) {
        if (!gate(player) || !requireRecord(player, entityUuid)) return;
        NpcRegistry.Record record = recordOf(entityUuid);
        player.tell(Tr.t("%sNPC entry %s: role %s · name %s · skin %s", Text.STRAJA_PREFIX, entityUuid,
                (record.role == null ? "—" : NpcAdminService.roleName(record.role)),
                (record.displayName == null ? "—" : record.displayName),
                (record.skin == null ? "—" : record.skin)));
    }

    @Override
    public boolean npcStillRegistered(String entityUuid) {
        return recordOf(entityUuid) != null;
    }

    private NpcRegistry.Record recordOf(String entityUuid) {
        if (entityUuid == null || entityUuid.isEmpty()) return null;
        return ctx.npcs().read().npcs.get(entityUuid);
    }

    private boolean requireRecord(PlayerGateway player, String entityUuid) {
        if (recordOf(entityUuid) != null) return true;
        player.refuse("straja.admintool.npc_gone", "straja.remedy.retry");
        return false;
    }

    // ---------------------------------------------------------------- AT-003 Patrol Wand

    @Override
    public void patrolClick(PlayerGateway player, String dimension, int x, int y, int z) {
        if (!gate(player)) return;
        AdminToolStore store = ctx.adminTools().read();
        var holder = state(store, player);
        int max = Math.max(1, ctx.policies().patrolMaxCheckpoints);
        for (int i = 0; i < holder.route.size(); i++) {
            if (holder.route.get(i).samePlace(dimension, x, y, z)) {
                holder.route.remove(i);
                ctx.adminTools().write(store);
                player.tell(Tr.t("Point removed. Route: %s points recorded (max %s).",
                        holder.route.size(), max));
                return;
            }
        }
        if (holder.route.size() >= max) {
            player.refuse("straja.admintool.route_limit", "straja.remedy.fix_retry", max);
            return;
        }
        var point = new AdminToolStore.Waypoint();
        point.dimension = dimension;
        point.x = x;
        point.y = y;
        point.z = z;
        holder.route.add(point);
        ctx.adminTools().write(store);
        player.tell(Tr.t("Point recorded at %s, %s, %s. Route: %s points (min %s, max %s).", x, y, z,
                holder.route.size(), Math.max(1, ctx.policies().patrolMinCheckpoints), max));
    }

    @Override
    public void patrolFinish(PlayerGateway player) {
        if (!gate(player)) return;
        AdminToolStore store = ctx.adminTools().read();
        var holder = state(store, player);
        for (var point : holder.route) {
            if (!player.dimension().equals(point.dimension)) {
                player.refuse("straja.admintool.route_dimension", "straja.remedy.fix_retry", point.dimension);
                return;
            }
        }
        var points = new ArrayList<double[]>();
        for (var point : holder.route) points.add(new double[]{point.x, point.y, point.z});
        if (guards.definePatrolRoute(player, player.dimension(), points)) {
            holder.route.clear();
            ctx.adminTools().write(store);
        }
    }

    @Override
    public void patrolStatus(PlayerGateway player) {
        if (!gate(player)) return;
        var holder = ctx.adminTools().read().holders.get(key(player));
        int recorded = holder == null ? 0 : holder.route.size();
        player.tell(Tr.t("Route in progress: %s points (min %s, max %s). Sneak + click on air to finish.", recorded, Math.max(1, ctx.policies().patrolMinCheckpoints),
                Math.max(1, ctx.policies().patrolMaxCheckpoints)));
    }

    // ---------------------------------------------------------------- AT-004 Survey Rod

    @Override
    public Menu surveyMenu(PlayerGateway player, String dimension, int x, int y, int z) {
        if (!gate(player)) return null;
        AdminToolStore store = ctx.adminTools().read();
        var holder = state(store, player);
        var target = new AdminToolStore.Waypoint();
        target.dimension = dimension;
        target.x = x;
        target.y = y;
        target.z = z;
        holder.surveyTarget = target;
        ctx.adminTools().write(store);
        var missing = SetupChecklist.missingLocations(ctx.setup().read());
        var actions = new ArrayList<MenuAction>();
        for (String locationKey : SetupData.LOCATION_KEYS) {
            actions.add(new MenuAction(
                    locationKey + (missing.contains(locationKey) ? Tr.t(" (missing)") : ""),
                    "tool-survey-stamp:" + locationKey));
        }
        if (!missing.isEmpty()) {
            actions.add(new MenuAction(Tr.t("Mark all missing ones here"), "tool-survey-all"));
        }
        return new Menu(Tr.t("%sSurvey point at %s, %s, %s; choose the location to mark:", Text.STRAJA_PREFIX, x, y, z), List.copyOf(actions));
    }

    @Override
    public void surveyStamp(PlayerGateway player, String locationKey) {
        if (!gate(player)) return;
        var target = surveyTarget(player);
        if (target == null) return;
        guards.stampLocation(player, locationKey, target.dimension, target.x, target.y, target.z);
    }

    @Override
    public void surveyStampAllMissing(PlayerGateway player) {
        if (!gate(player)) return;
        var target = surveyTarget(player);
        if (target == null) return;
        if (!players.isCommissioner(player)) {
            player.refuse("straja.admintool.locations_commissioner", "straja.remedy.ask_commissioner");
            return;
        }
        var missing = SetupChecklist.missingLocations(ctx.setup().read());
        if (missing.isEmpty()) {
            player.refuse("straja.admintool.locations_done", "straja.remedy.fix_retry");
            return;
        }
        for (String locationKey : missing) {
            guards.stampLocation(player, locationKey, target.dimension, target.x, target.y, target.z);
        }
        player.tell(Tr.t("%s missing locations were marked at %s, %s, %s.", missing.size(), target.x,
                target.y, target.z));
    }

    @Override
    public boolean surveyPending(PlayerGateway player) {
        var holder = ctx.adminTools().read().holders.get(key(player));
        return holder != null && holder.surveyTarget != null;
    }

    private AdminToolStore.Waypoint surveyTarget(PlayerGateway player) {
        var holder = ctx.adminTools().read().holders.get(key(player));
        var target = holder == null ? null : holder.surveyTarget;
        if (target == null) {
            player.refuse("straja.admintool.no_survey", "straja.remedy.fix_retry");
            return null;
        }
        if (!player.dimension().equals(target.dimension)) {
            player.refuse("straja.admintool.survey_dimension", "straja.remedy.fix_retry", target.dimension);
            return null;
        }
        return target;
    }

    // ---------------------------------------------------------------- AT-005 Boundary Marker

    @Override
    public boolean cellClick(PlayerGateway player, String dimension, int x, int y, int z) {
        if (!gate(player)) return false;
        AdminToolStore store = ctx.adminTools().read();
        var holder = state(store, player);
        if (holder.cellCornerA == null || holder.cellCornerB != null) {
            var corner = new AdminToolStore.Waypoint();
            corner.dimension = dimension;
            corner.x = x;
            corner.y = y;
            corner.z = z;
            holder.cellCornerA = corner;
            holder.cellCornerB = null;
            ctx.adminTools().write(store);
            player.tell(Tr.t("First cell corner at %s, %s, %s. Click the opposite corner to continue.",
                    x, y, z));
            return false;
        }
        if (!dimension.equals(holder.cellCornerA.dimension)) {
            String cellDimension = holder.cellCornerA.dimension;
            holder.cellCornerA = null;
            ctx.adminTools().write(store);
            player.refuse("straja.admintool.cell_cross_dimension", "straja.remedy.fix_retry");
            return false;
        }
        var corner = new AdminToolStore.Waypoint();
        corner.dimension = dimension;
        corner.x = x;
        corner.y = y;
        corner.z = z;
        holder.cellCornerB = corner;
        ctx.adminTools().write(store);
        player.tell(Tr.t("Cell marked out: (%s, %s, %s) ↔ (%s, %s, %s).", holder.cellCornerA.x,
                holder.cellCornerA.y, holder.cellCornerA.z, x, y, z));
        return true;
    }

    @Override
    public void cellConfirm(PlayerGateway player) {
        if (!gate(player)) return;
        AdminToolStore store = ctx.adminTools().read();
        var holder = store.holders.get(key(player));
        if (holder == null || holder.cellCornerA == null || holder.cellCornerB == null) {
            player.refuse("straja.admintool.select_corners", "straja.remedy.fix_retry");
            return;
        }
        var a = holder.cellCornerA;
        var b = holder.cellCornerB;
        if (!player.dimension().equals(a.dimension)) {
            player.refuse("straja.admintool.cell_dimension", "straja.remedy.fix_retry", a.dimension);
            return;
        }
        holder.cellCornerA = null;
        holder.cellCornerB = null;
        ctx.adminTools().write(store);
        prison.createCellFromClicks(player, a.dimension, new int[]{a.x, a.y, a.z}, new int[]{b.x, b.y, b.z});
    }

    @Override
    public boolean cellSelectionReady(PlayerGateway player) {
        var holder = ctx.adminTools().read().holders.get(key(player));
        return holder != null && holder.cellCornerA != null && holder.cellCornerB != null;
    }

    // ---------------------------------------------------------------- AT-006 NPC Cloner

    @Override
    public void cloneCapture(PlayerGateway player, String entityUuid) {
        if (!gate(player)) return;
        NpcRegistry.Record record = recordOf(entityUuid);
        if (record == null) {
            // Apply-mode: with a template already captured, clicking an
            // unregistered entity binds the template's role onto it in
            // place — the "copy the logic, keep the appearance" gesture.
            var holder = ctx.adminTools().read().holders.get(key(player));
            var held = holder == null ? null : holder.cloneTemplate;
            if (held != null && held.role != null) {
                if (npcs.assignRole(entityUuid, held.role).ok()) {
                    player.tell(Tr.t("Role %s was attached to the existing entity; its look does not change.", held.role));
                }
                return;
            }
            player.refuse("straja.admintool.cloner_npc", "straja.remedy.fix_retry");
            return;
        }
        AdminToolStore store = ctx.adminTools().read();
        var template = new AdminToolStore.CloneTemplate();
        template.role = record.role;
        template.name = record.displayName;
        template.skin = record.skin;
        state(store, player).cloneTemplate = template;
        ctx.adminTools().write(store);
        player.tell(Tr.t("Template captured: %s (role: %s).",
                (template.name != null ? template.name : entityUuid),
                (template.role != null ? template.role : "—")));
    }

    @Override
    public CloneTemplate cloneSpawnAt(PlayerGateway player, String dimension, int x, int y, int z) {
        if (!gate(player)) return null;
        var holder = ctx.adminTools().read().holders.get(key(player));
        var template = holder == null ? null : holder.cloneTemplate;
        if (template == null || template.role == null) {
            player.refuse("straja.admintool.no_template", "straja.remedy.fix_retry");
            return null;
        }
        if (dimension != null && !dimension.equals(player.dimension())) {
            player.refuse("straja.admintool.clone_dimension", "straja.remedy.fix_retry", dimension);
            return null;
        }
        return new CloneTemplate(template.role, template.name, template.skin);
    }

    @Override
    public void registerClone(PlayerGateway player, String entityUuid) {
        if (!gate(player)) return;
        var holder = ctx.adminTools().read().holders.get(key(player));
        var template = holder == null ? null : holder.cloneTemplate;
        if (template == null || template.role == null) {
            player.refuse("straja.admintool.clone_fail", "straja.remedy.retry");
            return;
        }
        npcs.register(entityUuid, template.role);
        if (template.name != null) npcs.setName(entityUuid, template.name);
        if (template.skin != null) npcs.setSkin(entityUuid, template.skin);
        player.tell(Tr.t("Copy registered: %s (role: %s).", entityUuid, template.role));
    }

    @Override
    public void cloneClear(PlayerGateway player) {
        if (!gate(player)) return;
        AdminToolStore store = ctx.adminTools().read();
        var holder = store.holders.get(key(player));
        if (holder == null || holder.cloneTemplate == null) {
            player.refuse("straja.admintool.nothing_to_clear", "straja.remedy.fix_retry");
            return;
        }
        holder.cloneTemplate = null;
        ctx.adminTools().write(store);
        player.tell(Tr.t("The clone template was cleared."));
    }
}
