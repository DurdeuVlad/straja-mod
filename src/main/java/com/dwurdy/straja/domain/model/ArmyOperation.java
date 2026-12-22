package com.dwurdy.straja.domain.model;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * One scheduled unit operation — training, patrol or exercise. Members
 * sign up while it is SCHEDULED (or walk up and report while ACTIVE); the
 * server clock starts and completes it — no admin babysitting. Completion
 * awards every reported participant service blocks and moves the unit's
 * readiness by turnout.
 */
public class ArmyOperation {
    public enum Kind {
        /** Drill — the default formation exercise. */
        TRAINING("INSTRUCTIE", 2, Tr.n("Training")),
        /** Patrol sweep — a longer field operation. */
        PATROL("PATRULA", 3, Tr.n("Patrol")),
        /** Full exercise — the biggest reward and readiness swing. */
        EXERCISE("EXERCITIU", 4, Tr.n("Exercise"));

        /** The name in saved worlds; it predates the English constants. */
        public final String savedName;
        public final int rewardBlocks;
        private final String label;

        Kind(String savedName, int rewardBlocks, String label) {
            this.savedName = savedName;
            this.rewardBlocks = rewardBlocks;
            this.label = label;
        }

        public String label() {
            return Tr.t(label);
        }

        public static Kind byName(String value) {
            for (Kind kind : values()) {
                String wanted = value == null ? "" : value.trim();
                if (kind.name().equalsIgnoreCase(wanted) || kind.savedName.equalsIgnoreCase(wanted)) return kind;
            }
            return null;
        }
    }

    public enum Status { SCHEDULED, ACTIVE, COMPLETED, FAILED, CANCELLED }

    public String operationId = "";
    public String unitId = "";
    public Kind kind = Kind.TRAINING;
    public Status status = Status.SCHEDULED;
    /** Wall-clock window (millis): starts at {@code scheduledStart}, musters
     *  until {@code scheduledEnd}. */
    public long scheduledStart;
    public long scheduledEnd;
    /** Officer/commander/auto scheduler that created the op. */
    public String scheduledBy = "";
    /** Members who committed while SCHEDULED. */
    public Set<String> signups = new LinkedHashSet<>();
    /** Members who actually reported while ACTIVE — the turnout. */
    public Set<String> participants = new LinkedHashSet<>();
    public int awardedBlocks;
    public String resultNote = "";
    public long createdAt;
    public long completedAt;
    public long version;

    public Set<String> ensureSignups() {
        if (signups == null) signups = new LinkedHashSet<>();
        return signups;
    }

    public Set<String> ensureParticipants() {
        if (participants == null) participants = new LinkedHashSet<>();
        return participants;
    }
}
