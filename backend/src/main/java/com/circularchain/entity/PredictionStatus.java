package com.circularchain.entity;

public enum PredictionStatus {
    SUGGESTED,
    ACCEPTED,
    REJECTED,
    NEEDS_REVIEW,
    /** A human replaced the suggested label with the confirmed material. */
    CORRECTED
}
