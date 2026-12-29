package com.dwurdy.straja.adapter.in.command;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.NbtPathArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class CommandParsingTest {
    private static final Pattern COMMAND = Pattern.compile("(?:^\\s*|`)/straja (.*?)(?:`| {3,}|$)");
    private static final Pattern PARAMETER = Pattern.compile("<([^>]+)>|\\[([^]]+)]");

    @Test
    void quickstartAndPunctuatedArgumentsParseCompletely() throws IOException {
        var dispatcher = new CommandDispatcher<CommandSourceStack>();
        StrajaCommands.onRegisterCommands(new RegisterCommandsEvent(dispatcher, Commands.CommandSelection.ALL, null));
        var source = new CommandSourceStack(CommandSource.NULL, Vec3.ZERO, Vec2.ZERO, null,
                4, "Console", Component.literal("Console"), null, null);
        var lines = new ArrayList<String>();
        for (String line : Files.readAllLines(Path.of("docs/admin-quickstart.md"))) {
            var match = COMMAND.matcher(line);
            while (match.find()) expand(lines, match.group(1));
        }
        assertFalse(lines.isEmpty());
        for (String command : List.of(
                "camp register mine Mine 100,40,100 160,80,160",
                "camp register mine Mine 100 40 100 160 80 160",
                "checkpoint arrestdest gate CAMP:mine", "checkpoint arrestdest gate CELL",
                "desk set-price shop minecraft:dirt 5", "desk sell shop minecraft:dirt 5",
                "checkpoint illegal add|remove minecraft:dirt [site]",
                "checkpoint carryban add|remove gate guard minecraft:dirt",
                "storage deposit Alex minecraft:dirt 5",
                "equipment issue Alex none minecraft:dirt 5 op1",
                "equipment return Alex minecraft:dirt 5 op2",
                "mission draft write 30 2030-01-01T12:30 5 Patrol the gate",
                "mission draft write 30 now 5 Patrol",
                "test mission-draft Alex write 30 2030-01-01T12:30 5 Patrol the gate",
                "equipment lost EQI-1-12345678:EQL-2-abcdef01 5",
                "equipment destroyed EQI-1-12345678:EQL-2-abcdef01 5",
                "equipment waive EQI-1-12345678:EQL-2-abcdef01 DOC-3-12345678",
                "equipment debt LEGACY:00000000-0000-0000-0000-000000000001:minecraft:dirt:",
                "equipment fulfill EQI-1 EQL-2 5 tool legacy-fulfill:EQI-1:EQL-2:5:tool",
                "campaign fulfill QUO-1 1 MISSION_COMPLETE:42",
                "mission generator publish MINER Alex generator:MINER:00000000-0000-0000-0000-000000000001:20000",
                "artifact check|revoke HQ:123",
                "station set-message-template hq {receptionist}|{secretariat}|{armorer}|{trainer}|{commissionerOffice}|{prison}|faq.locations.first Main hall",
                "npc set-skin guard straja:textures/entity/npc/guard.png",
                "test tool-wand-skin Alex guard straja:textures/entity/npc/guard.png")) {
            expand(lines, command);
        }
        lines.add("strajastorage deposit Alex minecraft:dirt 5");
        assertAll(lines.stream().map(input -> () -> {
            var result = dispatcher.parse(input, source);
            assertTrue(result.getExceptions().isEmpty(), () -> input + " " + result.getExceptions());
            assertFalse(result.getReader().canRead(), () -> input + " left " + result.getReader().getRemaining());
            assertNotNull(result.getContext().getCommand(), input);
        }));
        assertNotNull(dispatcher.parse("straja camp register mine Mine", source).getContext().getCommand(),
                "Missing corners must reach the bad_bounds refusal");
        for (String skin : List.of("guard", "straja:textures/entity/npc/guard.png")) {
            String input = "straja npc set-skin guard " + skin;
            assertEquals(skin, NpcCommands.skinName(dispatcher.parse(input, source).getContext().build(input)));
        }
        String sale = "straja desk sell shop dirt 5";
        assertEquals("minecraft:dirt", ResourceLocationArgument.getId(
                dispatcher.parse(sale, source).getContext().build(sale), "item").toString());
        String draft = "straja mission draft write 30 2030-01-01T12:30 5 Patrol";
        assertEquals("2030-01-01T12:30", NbtPathArgument.getPath(
                dispatcher.parse(draft, source).getContext().build(draft), "start").toString());
    }

    private static void expand(List<String> lines, String command) {
        String[] branches = command.split(" \\| ");
        if (branches.length > 1) {
            String prefix = command.substring(0, command.indexOf(' ') + 1);
            expand(lines, branches[0]);
            for (int i = 1; i < branches.length; i++) {
                expand(lines, branches[i].startsWith("/straja ") ? branches[i].substring(8) : prefix + branches[i]);
            }
            return;
        }
        var parameter = PARAMETER.matcher(command);
        if (parameter.find()) {
            String before = command.substring(0, parameter.start());
            String after = command.substring(parameter.end());
            boolean optional = parameter.group(2) != null;
            if (optional) expand(lines, before.stripTrailing());
            String name = parameter.group(optional ? 2 : 1);
            String value = switch (name) {
                case "player", "online player", "seller", "name or id" -> "Alex";
                case "id", "camp", "desk", "name", "npc name or uuid", "checkpoint",
                        "site", "rank", "template", "reason" -> "mine";
                case "brass per hour", "bronze", "amount", "price", "x" -> "5";
                case "item", "mod:item" -> "minecraft:dirt";
                case "minX,minY,minZ" -> "100,40,100";
                case "maxX,maxY,maxZ" -> "160,80,160";
                default -> throw new AssertionError("Missing example for " + name);
            };
            expand(lines, before + value + after);
            return;
        }
        for (String token : command.split(" ")) {
            if (token.contains("|")) {
                for (String alternative : token.split("\\|")) expand(lines, command.replace(token, alternative));
                return;
            }
        }
        lines.add("straja " + command);
    }
}
