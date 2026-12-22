package com.dwurdy.straja.domain.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure setup-completeness view: which pieces of the Straja installation are
 * still missing. Shared by the guided /straja setup checklist and the
 * commissioner login nudge; no framework types.
 */
public final class SetupChecklist {
    private SetupChecklist() {}

    /**
     * Install-state probes the checklist cannot reach itself: policies are
     * already domain-owned, while cell counts, station health and the
     * appointed-commissioner marker are read by the runtime and handed in
     * pre-computed.
     */
    public record Probes(StrajaPolicies policies, int prisonCells, List<String> stationErrors,
                         String appointedCommissioner) {
        public Probes {
            stationErrors = stationErrors == null ? List.of() : List.copyOf(stationErrors);
            appointedCommissioner = appointedCommissioner == null ? "" : appointedCommissioner;
        }

        /** Legacy construction — pre-appointment runtimes without the marker. */
        public Probes(StrajaPolicies policies, int prisonCells, List<String> stationErrors) {
            this(policies, prisonCells, stationErrors, "");
        }
    }

    public static List<String> missingLocations(SetupData setup) {
        var missing = new ArrayList<String>();
        for (String key : SetupData.LOCATION_KEYS) {
            if (setup.location(key) == null) missing.add(key);
        }
        return List.copyOf(missing);
    }

    public static List<String> unplacedCheckpoints(SetupData setup) {
        var missing = new ArrayList<String>();
        for (var point : setup.checkpoints) {
            if (!point.isPlaced()) missing.add(point.id);
        }
        return List.copyOf(missing);
    }

    /**
     * Expected roles not present in the persisted NPC registry.
     * {@code expectedRoles} is supplied by the application layer (the role
     * catalog lives there); order is preserved for display and batch spawn.
     */
    public static List<String> missingNpcRoles(NpcRegistry registry, List<String> expectedRoles) {
        var present = new java.util.HashSet<String>();
        for (var record : registry.npcs.values()) {
            if (record != null && record.role != null) present.add(record.role);
        }
        var missing = new ArrayList<String>();
        for (String role : expectedRoles) {
            if (!present.contains(role) && !("trainer".equals(role) && present.contains("recruiter"))) {
                missing.add(role);
            }
        }
        return List.copyOf(missing);
    }

    /**
     * A commissioner is appointed when the personnel appointment exists (the
     * in-world selection from {@code /straja setup commissioner}) or a legacy
     * identity is still pinned in config.
     */
    public static boolean commissionerAppointed(Probes probes) {
        if (!blank(probes.appointedCommissioner())) return true;
        var policies = probes.policies();
        return policies != null
                && (!blank(policies.commissionerUuid) || !blank(policies.commissionerName));
    }

    /** At least one discovered cell must exist for detention to work. */
    public static boolean prisonCellsConfigured(Probes probes) {
        return probes.prisonCells() > 0;
    }

    /** The item-coin adapter needs at least one configured denomination. */
    public static boolean currencyConfigured(Probes probes) {
        var policies = probes.policies();
        return policies != null && policies.coinItemIds != null && !policies.coinItemIds.isEmpty();
    }

    public static boolean stationsReady(Probes probes) {
        return probes.stationErrors().isEmpty();
    }

    /**
     * Merges the fallback-chain validation with hq presence/enabled so the
     * checklist shows one station health line.
     */
    public static List<String> stationProblems(Station hq, List<String> fallbackErrors) {
        var problems = new ArrayList<>(fallbackErrors == null ? List.<String>of() : fallbackErrors);
        if (hq == null) problems.add("missing:hq");
        else if (!hq.enabled) problems.add("disabled:hq");
        return List.copyOf(problems);
    }

    /** One-line next-step hint; null when nothing is missing. */
    public static String nextStep(SetupData setup, NpcRegistry registry, List<String> expectedRoles,
                                  Probes probes) {
        if (!commissionerAppointed(probes)) {
            return Tr.t("No Commissioner is appointed; run /straja setup commissioner <player> to appoint "
                    + "one in game.");
        }
        if (!missingLocations(setup).isEmpty()) {
            return Tr.t("Admin locations are missing; stand where you want the desks and run /straja setup here.");
        }
        if (!unplacedCheckpoints(setup).isEmpty()) {
            return Tr.t("Patrol checkpoints are missing; /straja setup patrol creates a square route around you.");
        }
        if (!missingNpcRoles(registry, expectedRoles).isEmpty()) {
            return Tr.t("NPCs are missing: configure their locations and run /straja setup npcs.");
        }
        if (!prisonCellsConfigured(probes)) {
            return Tr.t("Detention cells are missing; take prison_marker from /straja setup tools and mark "
                    + "two corners of a cell.");
        }
        if (!currencyConfigured(probes)) {
            return Tr.t("The economy is not configured; set coinItemIds in straja-server.toml and restart.");
        }
        if (!stationsReady(probes)) {
            return Tr.t("The station setup is invalid; fix the fallback chain and check it again with "
                    + "/straja station validate.");
        }
        return null;
    }

    /** True only when every setup category is complete. */
    public static boolean isComplete(SetupData setup, NpcRegistry registry, List<String> expectedRoles,
                                     Probes probes) {
        return nextStep(setup, registry, expectedRoles, probes) == null;
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
