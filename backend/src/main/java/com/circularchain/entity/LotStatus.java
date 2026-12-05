package com.circularchain.entity;

import java.util.EnumSet;
import java.util.Set;

/**
 * Lot lifecycle. The allowed transitions are enforced in one place so that
 * every code path (sync, matching, handover) obeys the same rules.
 */
public enum LotStatus {
    /** Saved on the phone, not yet received by the server. */
    DRAFT,
    /** Received and stored by the server. */
    SYNCED,
    /** A recycler has been selected by the collector. */
    MATCHED,
    /** Recycler accepted the lot; handover is in progress. */
    HANDED_OVER,
    /** Handover confirmed and ledger entry written. */
    COMPLETED,
    /** Recycler rejected the lot; collector may choose another. */
    REJECTED;

    public Set<LotStatus> allowedNext() {
        return switch (this) {
            case DRAFT -> EnumSet.of(SYNCED, REJECTED);
            case SYNCED -> EnumSet.of(MATCHED, REJECTED);
            case MATCHED -> EnumSet.of(HANDED_OVER, REJECTED, SYNCED);
            case HANDED_OVER -> EnumSet.of(COMPLETED, REJECTED);
            case COMPLETED -> EnumSet.noneOf(LotStatus.class);
            case REJECTED -> EnumSet.of(MATCHED);
        };
    }

    public boolean canMoveTo(LotStatus next) {
        return allowedNext().contains(next);
    }
}
