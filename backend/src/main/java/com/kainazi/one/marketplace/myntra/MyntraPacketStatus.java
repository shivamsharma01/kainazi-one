package com.kainazi.one.marketplace.myntra;

import java.util.EnumSet;
import java.util.Set;

/**
 * Our bookkeeping of what we did with a packet — not Myntra's (unverified) status vocabulary.
 *
 * <p>Progression is monotonic by rank so a later GET packet cannot regress READY_TO_SHIP to FETCHED.
 * FETCHED and DOCUMENTS_FETCHED are both rank 1 (reads vs document download) and may coexist at that
 * rank; READY_TO_SHIP (rank 2) is strictly later.
 */
public enum MyntraPacketStatus {
    REGISTERED(0),
    FETCHED(1),
    DOCUMENTS_FETCHED(1),
    READY_TO_SHIP(2);

    private final int rank;

    MyntraPacketStatus(int rank) {
        this.rank = rank;
    }

    public int rank() {
        return rank;
    }

    /**
     * Same-rank peers that may replace each other (document fetch vs packet GET after documents).
     * READY_TO_SHIP never yields to a same-or-lower rank.
     */
    static Set<MyntraPacketStatus> sameRankPeers(MyntraPacketStatus status) {
        return switch (status) {
            case FETCHED, DOCUMENTS_FETCHED -> EnumSet.of(FETCHED, DOCUMENTS_FETCHED);
            default -> EnumSet.of(status);
        };
    }
}
