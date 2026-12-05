package com.circularchain.entity;

/**
 * Where a price record came from. Only SOURCED prices are used for real
 * market intelligence; SIMULATED rows exist for demos and must be labelled.
 */
public enum PriceKind {
    SOURCED,
    SIMULATED
}
