package com.dwurdy.straja.domain.model;

/**
 * Straja rank ladder per docs/gameplay-decisions.md §2:
 * Stagiar → Străjer → Locotenent → Căpitan → Colonel. Comisar is a
 * personnel flag, not a ladder step. Numeric levels match the persisted
 * format; the former Sergent/Inspector levels map to Locotenent/Căpitan.
 */
public enum Rank {
    CIVIL(0, Tr.n("Civilian")),
    TRAINEE(1, Tr.n("Trainee")),
    GUARD(2, Tr.n("Guard")),
    LIEUTENANT(3, Tr.n("Lieutenant")),
    CAPTAIN(4, Tr.n("Captain")),
    COLONEL(5, "Colonel");

    private final int level;
    private final String displayName;

    Rank(int level, String displayName) {
        this.level = level;
        this.displayName = displayName;
    }

    public int level() {
        return level;
    }

    /** Static fallback name — prefer {@code StrajaPolicies.rankName(level)} for display. */
    public String displayName() {
        return Tr.t(displayName);
    }

    public static Rank of(int level) {
        for (Rank rank : values()) {
            if (rank.level == level) return rank;
        }
        return CIVIL;
    }

    public boolean atLeast(Rank other) {
        return level >= other.level;
    }
}
