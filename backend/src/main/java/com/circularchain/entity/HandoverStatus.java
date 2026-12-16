package com.circularchain.entity;

/** Handover state. A transaction completes only after both parties confirm. */
public enum HandoverStatus {
    /** Recycler submitted the final weight and price; waiting for the collector. */
    PENDING_CONFIRMATION,
    /** Both parties confirmed; the ledger earning exists. */
    COMPLETED,
    /** The recycler withdrew the submission before confirmation. */
    REJECTED,
    /** The collector rejected the weight or price; an administrator can review. */
    DISPUTED
}
