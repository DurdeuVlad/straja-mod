package com.dwurdy.straja.adapter.in.command;

import java.util.Map;

/** Pure command permission manifest; deliberately has no Minecraft runtime dependency. */
final class CommandPermissions {
    static final int ADMIN = 3;
    static final int SETUP = 4;

    private static final Map<String, Integer> ROOT_LEVELS = Map.ofEntries(
            Map.entry("backup", ADMIN),
            Map.entry("personnel", ADMIN),
            Map.entry("promotion", ADMIN),
            Map.entry("document", ADMIN),
            Map.entry("equipment", ADMIN),
            Map.entry("mobilization", ADMIN),
            Map.entry("campaign", ADMIN),
            Map.entry("unit", ADMIN),
            Map.entry("settlement", ADMIN),
            Map.entry("outbox", ADMIN),
            Map.entry("doctor", ADMIN),
            Map.entry("station", ADMIN),
            Map.entry("station validate", SETUP),
            Map.entry("station create", SETUP),
            Map.entry("station remove", SETUP),
            Map.entry("station set-fallback", SETUP),
            Map.entry("station set-jurisdiction", SETUP),
            Map.entry("station set-location", SETUP),
            Map.entry("station set-message-template", SETUP),
            Map.entry("station bind-npc", SETUP),
            Map.entry("outbox test", SETUP),
            Map.entry("invite", ADMIN),
            Map.entry("recruit", ADMIN),
            Map.entry("recrute", ADMIN),
            Map.entry("quiz", ADMIN),
            Map.entry("start", ADMIN),
            Map.entry("checkpoint", ADMIN),
            Map.entry("checkpoint add", SETUP),
            Map.entry("checkpoint remove", SETUP),
            Map.entry("stop", 0),
            Map.entry("special", ADMIN),
            Map.entry("resign", ADMIN),
            Map.entry("demisie", ADMIN),
            Map.entry("rejoin", ADMIN),
            Map.entry("salary", ADMIN),
            Map.entry("coins", ADMIN),
            Map.entry("food", ADMIN),
            Map.entry("kit", ADMIN),
            Map.entry("merit", ADMIN),
            Map.entry("promote", ADMIN),
            Map.entry("demote", ADMIN),
            Map.entry("suspend", ADMIN),
            Map.entry("fire", ADMIN),
            Map.entry("reinstate", ADMIN),
            Map.entry("faction", ADMIN),
            Map.entry("specialization", ADMIN),
            Map.entry("set-checkpoint", SETUP),
            Map.entry("set-mission-time", SETUP),
            Map.entry("set-location", SETUP),
            Map.entry("setup", SETUP),
            Map.entry("policy", SETUP),
            Map.entry("config", SETUP),
            Map.entry("commissioner", SETUP),
            Map.entry("report", ADMIN),
            Map.entry("storage", ADMIN),
            Map.entry("message", ADMIN),
            Map.entry("request", ADMIN),
            Map.entry("inbox", ADMIN),
            Map.entry("mission", ADMIN),
            Map.entry("cuffs", ADMIN),
            Map.entry("prison", ADMIN),
            Map.entry("fine", ADMIN),
            Map.entry("complaint", ADMIN),
            Map.entry("room", ADMIN),
            Map.entry("archive", ADMIN),
            Map.entry("identity", ADMIN),
            Map.entry("artifact", ADMIN),
            Map.entry("inspector grant", ADMIN),
            Map.entry("inspector revoke", ADMIN),
            Map.entry("inspector list", ADMIN),
            Map.entry("transporter grant", ADMIN),
            Map.entry("transporter revoke", ADMIN),
            Map.entry("transporter list", ADMIN),
            Map.entry("license", 0),
            Map.entry("book", ADMIN),
            Map.entry("inspect", 0),
            Map.entry("migrate", SETUP),
            Map.entry("emergency", ADMIN),
            Map.entry("npc", SETUP),
            Map.entry("debug", SETUP),
            Map.entry("test", SETUP),
            Map.entry("ajutor", 0),
            Map.entry("dispatch", 0),
            Map.entry("manhunt", 0),
            Map.entry("transfer", 0),
            Map.entry("zone", ADMIN),
            Map.entry("bribe", 0),
            Map.entry("search", 0),
            Map.entry("post", ADMIN),
            Map.entry("poster", ADMIN),
            Map.entry("board", 0),
            Map.entry("letter", ADMIN),
            Map.entry("payroll", 2),
            Map.entry("job", 0),
            Map.entry("jobpost", ADMIN),
            Map.entry("trade", 0),
            Map.entry("iou", 0),
            Map.entry("parole", 0),
            Map.entry("status", 0),
            Map.entry("rules", 0),
            Map.entry("regulament", 0),
            Map.entry("verificare", 0),
            Map.entry("frisk", 0),
            Map.entry("predare", 0),
            Map.entry("surrender", 0),
            Map.entry("denunt", 0),
            Map.entry("denounce", 0),
            Map.entry("npc-action", 0));

    /** Romanian command names from the first releases: they keep working beside the English ones. */
    static final Map<String, String> ROMANIAN_NAMES = Map.of(
            "regulament", "rules", "recrute", "recruit", "demisie", "resign",
            "verificare", "frisk", "predare", "surrender", "denunt", "denounce");

    private CommandPermissions() {}

    /**
     * The name under which the list holds a command: "station validate" is on
     * it, "station list" goes with "station". Romanian names give the English one.
     */
    static String listed(String command) {
        String[] words = command.trim().split(" ");
        if (words.length > 1 && ROOT_LEVELS.containsKey(words[0] + " " + words[1])) return words[0] + " " + words[1];
        return ROMANIAN_NAMES.getOrDefault(words[0], words[0]);
    }

    static int permissionLevel(String command) {
        if (command == null || command.isBlank()) return ADMIN;
        String normalized = command.trim();
        Integer exact = ROOT_LEVELS.get(normalized);
        if (exact != null) return exact;
        return ROOT_LEVELS.getOrDefault(listed(normalized), 0);
    }

    static boolean isAdminOnly(String command) {
        return permissionLevel(command) >= ADMIN;
    }

    /**
     * The raw root→permission manifest for source-level assertions. Root
     * {@code help} is deliberately unlisted: /straja help is the public
     * recovery surface (perm 0) while subtree help gating lives structurally
     * in {@code AdminCommandHelp.attach}.
     */
    static Map<String, Integer> rootLevels() {
        return ROOT_LEVELS;
    }
}
