package com.dwurdy.straja.domain.model;

import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A mission goal the server counts by itself. It is written as a tag in front
 * of the objective text, so every form, template and command that takes an
 * objective can set it: {@code [kill zombie 10] Clear the mine}. An objective
 * without a tag stays plain text that an officer judges.
 */
public record MissionObjective(Type type, String target, int count) {
    public enum Type { FETCH_ITEM, KILL_MOB, KILL_PLAYER }

    public static final int MAX_COUNT = 4096;

    private static final Pattern TAG = Pattern.compile("^\\s*\\[\\s*(\\S+)\\s+([^\\]]+?)\\s*\\]\\s*(.*)$",
            Pattern.DOTALL);
    private static final Pattern COUNTED = Pattern.compile("^(.+?)\\s+(\\d{1,9})$");
    private static final Pattern REGISTRY_ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_/.-]+");
    private static final List<String> KILL = List.of("kill", "mob", "monstru", "ucide");
    private static final List<String> FETCH = List.of("fetch", "item", "bring", "adu");
    private static final List<String> PLAYER = List.of("player", "jucator");

    /**
     * What an objective text means: the counted goal, if any, and the text to
     * show. {@code error} is a message key when the tag names nothing usable.
     */
    public record Parsed(MissionObjective goal, String text, String error) {}

    public static Parsed parse(String raw, Predicate<String> knownItem, Predicate<String> knownEntity) {
        String text = raw == null ? "" : raw.trim();
        Matcher tag = TAG.matcher(text);
        if (!tag.matches()) return new Parsed(null, text, null);
        Type type = typeOf(tag.group(1).toLowerCase(Locale.ROOT));
        if (type == null) return new Parsed(null, text, null);

        String target = tag.group(2);
        int count = 1;
        Matcher counted = COUNTED.matcher(target);
        if (counted.matches()) {
            target = counted.group(1);
            count = Integer.parseInt(counted.group(2));
        }
        if (count < 1 || count > MAX_COUNT) return new Parsed(null, text, "straja.mission.goal_count");
        String id = target.toLowerCase(Locale.ROOT);
        if (!id.contains(":")) id = "minecraft:" + id;
        boolean wellFormed = REGISTRY_ID.matcher(id).matches();
        if (type == Type.FETCH_ITEM) {
            if (!wellFormed || !knownItem.test(id)) return new Parsed(null, text, "straja.mission.goal_item");
            target = id;
        } else if (type == Type.KILL_MOB) {
            if (wellFormed && knownEntity.test(id)) target = id;
            else if (target.contains(":")) return new Parsed(null, text, "straja.mission.goal_entity");
            // Anything else is the name of an NPC.
        }
        var goal = new MissionObjective(type, target, count);
        String rest = tag.group(3).trim();
        return new Parsed(goal, rest.isEmpty() ? goal.describe() : goal.describe() + " — " + rest, null);
    }

    private static Type typeOf(String verb) {
        return KILL.contains(verb) ? Type.KILL_MOB : FETCH.contains(verb) ? Type.FETCH_ITEM
                : PLAYER.contains(verb) ? Type.KILL_PLAYER : null;
    }

    public String describe() {
        return switch (type) {
            case FETCH_ITEM -> Tr.t("Bring %s × %s", count, label());
            case KILL_MOB -> Tr.t("Kill %s × %s", count, label());
            case KILL_PLAYER -> Tr.t("Defeat the player %s %s time(s)", target, count);
        };
    }

    /** "minecraft:iron_ingot" reads as "iron ingot". */
    private String label() {
        return target.contains(":") ? target.substring(target.indexOf(':') + 1).replace('_', ' ') : target;
    }

    public boolean countsKill(String entityId, String victimName, boolean victimIsPlayer) {
        return switch (type) {
            case KILL_PLAYER -> victimIsPlayer && target.equalsIgnoreCase(victimName);
            case KILL_MOB -> target.contains(":") ? target.equals(entityId)
                    : !victimIsPlayer && target.equalsIgnoreCase(victimName);
            case FETCH_ITEM -> false;
        };
    }
}
