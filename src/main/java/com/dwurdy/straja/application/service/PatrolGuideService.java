package com.dwurdy.straja.application.service;

import com.dwurdy.straja.domain.model.StrajaPolicies;
import com.dwurdy.straja.domain.model.Tr;
import java.util.ArrayList;
import java.util.List;

/**
 * #248 / #245 M3 — the patrol book content engine. Each world-day rotates a
 * deterministic slice of the defect catalogue, so today's edition shows
 * today's exemplars; a book stamped yesterday keeps yesterday's pages —
 * editions never auto-update, they go stale.
 *
 * <p>The guide deliberately describes <i>visual tells</i>, never tier names,
 * roll weights, or thresholds — a confiscated book must not leak the
 * detection mechanic to a forger who reads it.</p>
 */
public final class PatrolGuideService {

    /**
     * Defect exemplars an officer can check by eye alone. Mirrors the
     * malformed-mark families the generator actually emits (wrong/lost
     * separators, stray characters, letter-case breaks, absurd stamps) —
     * phrased as field tells, not mechanics.
     */
    private static final List<String> DEFECTS = List.of(
            Tr.n("A serial with a missing separator; you read something like #RC15 instead of #RC-15."),
            Tr.n("A serial with an extra letter at the end; #RC-15A does not exist in the registry."),
            Tr.n("A serial with a double dash: #RC--15. The registry never issues that."),
            Tr.n("A serial in lowercase: #rc-15. The official pattern is always uppercase."),
            Tr.n("A mark with a filler character at the end; #RC-15_ gives away a fake die."),
            Tr.n("A serial above the highest number the registry ever issued; ask the archivist."),
            Tr.n("A “confession” stamp: marks like #GUNS4U-13 or #TOTALLY-REAL-7 are crude fakes."),
            Tr.n("A real serial on the wrong item; the mark is clean but the registry says otherwise. "
                    + "That one is for an expert."));

    /** How many exemplars each edition prints. */
    public static final int DEFECTS_PER_EDITION = 3;

    /** Custom-data key stamped on the issued book — the edition's world-day. */
    public static final String PATROL_DAY_KEY = "StrajaPatrolDay";

    private final StrajaPolicies policies;

    public PatrolGuideService(StrajaPolicies policies) {
        this.policies = policies;
    }

    /** Edition tag stamped into the book's custom data. */
    public String edition(long worldDay) {
        return "ziua-" + Math.max(0, worldDay);
    }

    /** An edition goes stale the moment the world-day moves on. */
    public boolean stale(long issuedDay, long currentDay) {
        return issuedDay != currentDay;
    }

    /** The book's rendered pages for a given edition day. */
    public List<String> pages(long worldDay) {
        long day = Math.max(0, worldDay);
        String prefix = policies.artifactSerialPrefix == null
                || policies.artifactSerialPrefix.isBlank()
                ? "RC-" : policies.artifactSerialPrefix;
        List<String> pages = new ArrayList<>();
        pages.add(Tr.t("Patrol guide: edition %s\n\nStraja Commissariat: internal use. Do not show this "
                + "manual to civilians.", day));
        pages.add(Tr.t("The authentic mark\n\nA regulated item carries the mark \"#%sNNN\"; hash, prefix %s and "
                + "the serial number, no lowercase, no spaces, no suffixes.\n\nIn doubt? Check the "
                + "holder on the spot with /straja inspect <player> or send them to the inspection "
                + "desk.", prefix, prefix));
        pages.add(Tr.t("Sure signs of a forgery\n\nAny regulated goods WITHOUT a serial mark are "
                + "unregistered: confiscate them.\n\nThe gate catches absurd marks and wrong formats by "
                + "itself; you look for what slips past the machine."));
        for (String defect : rotatedDefects(day)) {
            pages.add(Tr.t("Example of a forgery\n\n%s", Tr.t(defect)));
        }
        pages.add(Tr.t("Closing\n\nEdition %s expires at midnight. Tomorrow's guide shows other examples; "
                + "pick up the new edition at the change of guard.", day));
        return pages;
    }

    /** The day's deterministic rotation through the defect catalogue —
     * a spread stride so consecutive editions show disjoint exemplars. */
    static List<String> rotatedDefects(long day) {
        int size = DEFECTS.size();
        int start = (int) Math.floorMod(day, size);
        List<String> out = new ArrayList<>(DEFECTS_PER_EDITION);
        for (int i = 0; i < DEFECTS_PER_EDITION; i++) {
            out.add(DEFECTS.get((start + i * DEFECTS_PER_EDITION) % size));
        }
        return out;
    }
}
