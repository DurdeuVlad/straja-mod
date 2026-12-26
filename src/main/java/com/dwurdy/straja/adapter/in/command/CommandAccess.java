package com.dwurdy.straja.adapter.in.command;

import com.dwurdy.straja.StrajaMod;
import com.dwurdy.straja.bootstrap.StrajaRuntime;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.server.permission.PermissionAPI;
import net.neoforged.neoforge.server.permission.events.PermissionGatherEvent;
import net.neoforged.neoforge.server.permission.nodes.PermissionNode;
import net.neoforged.neoforge.server.permission.nodes.PermissionTypes;

/**
 * Who may use which command. Each command of {@link CommandPermissions} has a
 * permission node {@code straja.command.<name>} for mods such as LuckPerms.
 * Without such a mod, or while a node is not set there, the op level decides;
 * {@code commands.adminLevel} and {@code commands.setupLevel} set those levels.
 */
public final class CommandAccess {
    private static final Map<String, PermissionNode<Boolean>> NODES = new TreeMap<>();

    static {
        CommandPermissions.rootLevels().forEach((command, level) -> {
            if (!hasNode(command)) return;
            NODES.put(command, new PermissionNode<>(StrajaMod.MOD_ID, "command." + command.replace(' ', '.'),
                    PermissionTypes.BOOLEAN,
                    (player, uuid, context) -> player != null && player.hasPermissions(configured(level))));
        });
    }

    private CommandAccess() {}

    public static void onGatherNodes(PermissionGatherEvent.Nodes event) {
        NODES.values().forEach(event::addNodes);
    }

    /** The gate of a command, for {@code requires}. */
    static Predicate<CommandSourceStack> of(String command) {
        return source -> may(source, command);
    }

    static boolean may(CommandSourceStack source, String command) {
        int level = configured(CommandPermissions.permissionLevel(command));
        ServerPlayer player = source.getPlayer();
        // The console, a command block or a function acts with its own level,
        // also when it acts for a player through /execute as.
        if (player == null || source.hasPermission(level) && !player.hasPermissions(level)) {
            return source.hasPermission(level);
        }
        return may(player, command, level);
    }

    private static boolean may(ServerPlayer player, String command, int level) {
        PermissionNode<Boolean> node = NODES.get(CommandPermissions.listed(command));
        // The first command list is made before the player is in the world. A
        // permission mod does not know the player yet, and asking it then ends
        // the login; onLogin sends the list again.
        if (node == null || !player.isAddedToLevel()) return player.hasPermissions(level);
        try {
            return PermissionAPI.getPermission(player, node);
        } catch (RuntimeException notAnswered) {
            StrajaMod.LOGGER.warn("The permission mod did not answer for {}; using the op level",
                    node.getNodeName(), notAnswered);
            return player.hasPermissions(level);
        }
    }

    /** True for a player who has the command by its node and not by being an operator. */
    static boolean isGrantedByNode(CommandSourceStack source, String command) {
        ServerPlayer player = source.getPlayer();
        int level = CommandPermissions.permissionLevel(command);
        return player != null && level > 0 && !player.hasPermissions(configured(level)) && may(source, command);
    }

    /** Sees the admin help: an operator, or a player with a node for any admin command. */
    static boolean isStaff(CommandSourceStack source) {
        if (source.hasPermission(adminLevel())) return true;
        return NODES.keySet().stream()
                .anyMatch(command -> CommandPermissions.isAdminOnly(command) && may(source, command));
    }

    /** Completes the command list of a player whose nodes say something else than the op level. */
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        completeList(event);
    }

    /** The list after a death is built before the new body is in the world, so nodes were not asked. */
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        completeList(event);
    }

    private static void completeList(PlayerEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        for (String command : NODES.keySet()) {
            int level = configured(CommandPermissions.permissionLevel(command));
            if (may(player, command, level) != player.hasPermissions(level)) {
                resend(player);
                return;
            }
        }
    }

    public static void resend(ServerPlayer player) {
        Commands commands = player.server.getCommands();
        commands.sendCommands(player);
    }

    static int adminLevel() {
        return configured(CommandPermissions.ADMIN);
    }

    static int setupLevel() {
        return configured(CommandPermissions.SETUP);
    }

    static int configured(int level) {
        StrajaRuntime runtime = StrajaRuntime.get();
        if (runtime == null) return level;
        return switch (level) {
            case CommandPermissions.ADMIN -> runtime.policies().commandAdminLevel;
            case CommandPermissions.SETUP -> runtime.policies().commandSetupLevel;
            default -> level;
        };
    }

    /** Buttons in chat and the help must always work; Romanian names share the node of the English one. */
    static boolean hasNode(String command) {
        return !command.equals("npc-action") && !command.equals("ajutor")
                && !CommandPermissions.ROMANIAN_NAMES.containsKey(command);
    }
}
