package com.dwurdy.straja.domain.model;

/**
 * Career ladder: two part-time tracks feed a shared full-time officer
 * corps, matching the announced distribution — enlisted (auto-join by
 * quiz) TRAINEE → STRAJER → SERGEANT; trades (petition-join) ZILIER →
 * MESERIAS → MESTER ("Maistru"); officers (petition-promote, full-time)
 * LIEUTENANT → CAPTAIN → MAIOR → COLONEL. All officer grades share the
 * same broad mechanical authority — specialties are RP flavor via
 * professions and rankName, not capability gates.
 *
 * <p>Persisted by enum name in Gson stores; {@link #of(String)} maps the
 * pre-remodel names so old saves read forward instead of failing closed
 * into corrupt_backup. The third enlisted rung is named SERGEANT rather
 * than SERGENT specifically so the persisted name MILITARY_SERGENT keeps
 * resolving to the pre-remodel officer tier (LIEUTENANT).
 */
public enum CareerGrade {
    MILITARY_TRAINEE("MILITARY_STAGIAR", CareerTrack.MILITARY, false, Tr.n("Trainee")),
    MILITARY_GUARD("MILITARY_STRAJER", CareerTrack.MILITARY, false, Tr.n("Guard")),
    MILITARY_SERGEANT("MILITARY_SERGEANT", CareerTrack.MILITARY, false, Tr.n("Sergeant")),
    PROFESSIONAL_DAY_LABORER("PROFESSIONAL_ZILIER", CareerTrack.PROFESSIONAL, false, Tr.n("Day Laborer")),
    PROFESSIONAL_TRADESMAN("PROFESSIONAL_MESERIAS", CareerTrack.PROFESSIONAL, false, Tr.n("Tradesman")),
    PROFESSIONAL_MASTER("PROFESSIONAL_MESTER", CareerTrack.PROFESSIONAL, false, Tr.n("Master")),
    OFFICER_LIEUTENANT("OFFICER_LOCOTENENT", CareerTrack.OFFICER, true, Tr.n("Lieutenant")),
    OFFICER_CAPTAIN("OFFICER_CAPITAN", CareerTrack.OFFICER, true, Tr.n("Captain")),
    OFFICER_MAJOR("OFFICER_MAIOR", CareerTrack.OFFICER, true, Tr.n("Major")),
    OFFICER_COLONEL("OFFICER_COLONEL", CareerTrack.OFFICER, true, Tr.n("Colonel"));

    private final String savedName;
    private final CareerTrack track;
    private final boolean fullTimeRequired;
    private final String displayName;

    CareerGrade(String savedName, CareerTrack track, boolean fullTimeRequired, String displayName) {
        this.savedName = savedName;
        this.track = track;
        this.fullTimeRequired = fullTimeRequired;
        this.displayName = displayName;
    }

    /**
     * The name in worlds and stores. It predates the English constants and
     * stays, so a world opens in older and newer versions alike.
     */
    public String savedName() { return savedName; }
    public CareerTrack track() { return track; }
    public boolean fullTimeRequired() { return fullTimeRequired; }
    public boolean isProfessional() { return track == CareerTrack.PROFESSIONAL; }
    public boolean isOfficer() { return track == CareerTrack.OFFICER; }

    /** Static fallback name — prefer {@code StrajaPolicies.rankName(grade)} for display. */
    public String displayName() { return Tr.t(displayName); }

    /**
     * The one bridge from the legacy {@link Rank} ladder into V2 grades.
     * Returns null for CIVIL and unknown levels so callers decide their own
     * default (projection tolerates CIVIL; promotion refuses it).
     */
    public static CareerGrade fromLegacyRank(Rank rank) {
        if (rank == null) return null;
        return switch (rank) {
            case TRAINEE -> MILITARY_TRAINEE;
            case GUARD -> MILITARY_GUARD;
            case LIEUTENANT -> OFFICER_LIEUTENANT;
            case CAPTAIN -> OFFICER_CAPTAIN;
            case COLONEL -> OFFICER_COLONEL;
            case CIVIL -> null;
        };
    }

    /**
     * The inverse bridge: this grade's level on the legacy {@link Rank}
     * ladder. Trades grades read as CIVIL — the V1 ladder has no trades
     * rung — and the added rungs project conservatively onto the nearest
     * lower rung the V1 ladder can express (SERGEANT → GUARD, MAIOR →
     * CAPTAIN); grade-aware surfaces distinguish what the projection cannot.
     */
    public int legacyRankLevel() {
        return switch (this) {
            case MILITARY_TRAINEE -> Rank.TRAINEE.level();
            case MILITARY_GUARD, MILITARY_SERGEANT -> Rank.GUARD.level();
            case OFFICER_LIEUTENANT -> Rank.LIEUTENANT.level();
            case OFFICER_CAPTAIN, OFFICER_MAJOR -> Rank.CAPTAIN.level();
            case OFFICER_COLONEL -> Rank.COLONEL.level();
            case PROFESSIONAL_DAY_LABORER, PROFESSIONAL_TRADESMAN,
                    PROFESSIONAL_MASTER -> Rank.CIVIL.level();
        };
    }

    /**
     * Next petitionable grade, or null at the top of the ladder. The two
     * part-time tracks both feed OFFICER_LIEUTENANT; officers climb
     * LT → CPT → MAIOR → COL. Single source of truth for promotion
     * transitions.
     */
    public CareerGrade nextGrade() {
        return switch (this) {
            case MILITARY_TRAINEE -> MILITARY_GUARD;
            case MILITARY_GUARD -> MILITARY_SERGEANT;
            case MILITARY_SERGEANT -> OFFICER_LIEUTENANT;
            case PROFESSIONAL_DAY_LABORER -> PROFESSIONAL_TRADESMAN;
            case PROFESSIONAL_TRADESMAN -> PROFESSIONAL_MASTER;
            case PROFESSIONAL_MASTER -> OFFICER_LIEUTENANT;
            case OFFICER_LIEUTENANT -> OFFICER_CAPTAIN;
            case OFFICER_CAPTAIN -> OFFICER_MAJOR;
            case OFFICER_MAJOR -> OFFICER_COLONEL;
            case OFFICER_COLONEL -> null;
        };
    }

    /**
     * Previous grade on the same ladder, or null at an entry rung. Returns
     * null for OFFICER_LIEUTENANT: its demotion target depends on the
     * member's entry-track origin and is resolved by PersonnelService.
     */
    public CareerGrade previousGrade() {
        return switch (this) {
            case MILITARY_GUARD -> MILITARY_TRAINEE;
            case MILITARY_SERGEANT -> MILITARY_GUARD;
            case PROFESSIONAL_TRADESMAN -> PROFESSIONAL_DAY_LABORER;
            case PROFESSIONAL_MASTER -> PROFESSIONAL_TRADESMAN;
            case OFFICER_CAPTAIN -> OFFICER_LIEUTENANT;
            case OFFICER_MAJOR -> OFFICER_CAPTAIN;
            case OFFICER_COLONEL -> OFFICER_MAJOR;
            case MILITARY_TRAINEE, PROFESSIONAL_DAY_LABORER, OFFICER_LIEUTENANT -> null;
        };
    }

    /**
     * The grade's rung on its career ladder, shared across tracks: entry
     * grades are step 1, second grades step 2, third grades step 3, and
     * the officer corps climbs steps 4–7. Promotion XP thresholds and the
     * exam bank key off this so the two part-time tracks share one policy
     * table and each soldier step draws a deeper pool than the last.
     */
    public int careerStep() {
        return switch (this) {
            case MILITARY_TRAINEE, PROFESSIONAL_DAY_LABORER -> 1;
            case MILITARY_GUARD, PROFESSIONAL_TRADESMAN -> 2;
            case MILITARY_SERGEANT, PROFESSIONAL_MASTER -> 3;
            case OFFICER_LIEUTENANT -> 4;
            case OFFICER_CAPTAIN -> 5;
            case OFFICER_MAJOR -> 6;
            case OFFICER_COLONEL -> 7;
        };
    }

    /**
     * Parses a user-typed grade token — enum names plus the friendly chat
     * aliases — after diacritic/case normalization. The single vocabulary for
     * grade names accepted from free text.
     */
    public static CareerGrade parse(String token) {
        if (token == null) return null;
        String normalized = java.text.Normalizer
                .normalize(token.trim(), java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toUpperCase(java.util.Locale.ROOT)
                .replace(' ', '_').replace('-', '_');
        CareerGrade parsed = of(normalized);
        if (parsed != null) return parsed;
        return switch (normalized) {
            case "STAGIAR", "TRAINEE" -> MILITARY_TRAINEE;
            case "STRAJER", "GUARD", "GENDARME", "JANDAR" -> MILITARY_GUARD;
            case "SERGENT", "SERGEANT" -> MILITARY_SERGEANT;
            case "ZILIER", "ZILER", "DAYMAN", "DAY_LABORER", "LABORER" -> PROFESSIONAL_DAY_LABORER;
            case "MESERIAS", "TRADESMAN" -> PROFESSIONAL_TRADESMAN;
            case "MESTER", "MAISTRU", "MASTER" -> PROFESSIONAL_MASTER;
            case "LOCOTENENT", "LIEUTENANT" -> OFFICER_LIEUTENANT;
            case "CAPITAN", "CAPTAIN", "INSPECTOR" -> OFFICER_CAPTAIN;
            case "MAIOR", "MAJOR" -> OFFICER_MAJOR;
            case "COLONEL" -> OFFICER_COLONEL;
            default -> null;
        };
    }

    /** Resolves a persisted enum name, mapping pre-remodel grade names. */
    public static CareerGrade of(String name) {
        if (name == null) return null;
        try {
            return valueOf(name);
        } catch (IllegalArgumentException error) {
            for (CareerGrade grade : values()) {
                if (grade.savedName.equals(name)) return grade;
            }
            return switch (name) {
                case "MILITARY_SERGENT" -> OFFICER_LIEUTENANT;
                case "PROFESSIONAL_STAGIAR_SPECIALIST" -> PROFESSIONAL_DAY_LABORER;
                case "PROFESSIONAL_SPECIALIST", "PROFESSIONAL_MAISTRU" -> PROFESSIONAL_MASTER;
                case "INSPECTOR" -> OFFICER_CAPTAIN;
                default -> null;
            };
        }
    }

    /**
     * Pre-remodel names this grade answers to on role-ban surfaces, so a
     * checkpoint configured against the old ladder keeps matching migrated
     * records. Officers also still answer the MILITARY track name — their
     * pre-remodel track — handled by the caller.
     */
    public java.util.Set<String> legacyRoleNames() {
        return switch (this) {
            case PROFESSIONAL_DAY_LABORER -> java.util.Set.of("PROFESSIONAL_STAGIAR_SPECIALIST");
            case PROFESSIONAL_MASTER -> java.util.Set.of("PROFESSIONAL_SPECIALIST", "PROFESSIONAL_MAISTRU");
            case OFFICER_LIEUTENANT -> java.util.Set.of("MILITARY_SERGENT");
            case OFFICER_CAPTAIN -> java.util.Set.of("INSPECTOR");
            default -> java.util.Set.of();
        };
    }
}
