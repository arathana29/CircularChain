package com.circularchain.matching;

import java.math.BigDecimal;

/**
 * Ranking parameters. In the Spring application these values are created from
 * {@code circularchain.matching.*} configuration, so the algorithm stays plain
 * Java and testable without a Spring context.
 */
public record MatchConfig(
        BigDecimal costPerKm,
        BigDecimal roadFactor,
        BigDecimal weightNetReturn,
        BigDecimal weightReliability,
        BigDecimal weightQuantityFit,
        BigDecimal maxDistanceKm
) {
    public MatchConfig {
        if (costPerKm == null || costPerKm.signum() < 0) {
            throw new IllegalArgumentException("costPerKm must be zero or positive");
        }
        if (roadFactor == null || roadFactor.compareTo(BigDecimal.ONE) < 0) {
            throw new IllegalArgumentException("roadFactor must be at least 1");
        }
        BigDecimal total = weightNetReturn.add(weightReliability).add(weightQuantityFit);
        if (total.compareTo(BigDecimal.ONE) != 0) {
            throw new IllegalArgumentException("Ranking weights must sum to 1.0 but sum to " + total);
        }
    }

    /** Convenience constructor with the documented defaults. */
    public static MatchConfig defaults() {
        return new MatchConfig(
                new BigDecimal("6.00"),
                new BigDecimal("1.3"),
                new BigDecimal("0.55"),
                new BigDecimal("0.25"),
                new BigDecimal("0.20"),
                new BigDecimal("150"));
    }
}
