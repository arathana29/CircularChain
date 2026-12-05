package com.circularchain.matching;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Standalone sample data used by {@link Demo} and by the matcher unit tests.
 * These recyclers are illustrative only and are never written to the database.
 */
public final class DemoData {

    public static final long PCB = 1L;
    public static final long CABLE = 2L;

    private DemoData() {
    }

    public static Lot sampleLot() {
        return new Lot(101L,
                List.of(new Lot.Line(PCB, new BigDecimal("12.0"))),
                new BigDecimal("11.016800"),
                new BigDecimal("76.955800"));
    }

    public static List<Recycler> sampleRecyclers() {
        return List.of(
                new Recycler(1L, "GreenLoop E-Recyclers",
                        new BigDecimal("11.050000"), new BigDecimal("77.000000"),
                        true, true, new BigDecimal("0.910"), new BigDecimal("5"),
                        Set.of(PCB, CABLE), Map.of(PCB, new BigDecimal("210.00"), CABLE, new BigDecimal("320.00"))),
                new Recycler(2L, "Kovai Metal Recovery",
                        new BigDecimal("10.990000"), new BigDecimal("76.970000"),
                        true, true, new BigDecimal("0.780"), new BigDecimal("40"),
                        Set.of(PCB), Map.of(PCB, new BigDecimal("230.00"))),
                new Recycler(3L, "Unverified Trader",
                        new BigDecimal("11.010000"), new BigDecimal("76.960000"),
                        true, false, new BigDecimal("0.990"), BigDecimal.ZERO,
                        Set.of(PCB), Map.of(PCB, new BigDecimal("400.00"))),
                new Recycler(4L, "Cable Only Recyclers",
                        new BigDecimal("11.020000"), new BigDecimal("76.980000"),
                        true, true, new BigDecimal("0.850"), BigDecimal.ZERO,
                        Set.of(CABLE), Map.of(CABLE, new BigDecimal("340.00"))));
    }
}
