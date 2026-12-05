package com.circularchain.matching;

import java.math.BigDecimal;

/**
 * One ranked recycler.
 *
 * @param distanceKm      Haversine distance x road factor (an estimate)
 * @param pricePerKg      weighted average price across the lot's materials
 * @param grossValue      pricePerKg x total weight
 * @param transportCost   distanceKm x cost per km
 * @param netReturn       grossValue - transportCost
 * @param quantityFit     0..1, how well the lot matches the recycler minimum
 * @param poolingSuitable true when the lot is below the minimum quantity
 * @param score           0..100 final ranking score
 */
public record MatchResult(
        long recyclerId,
        String recyclerName,
        BigDecimal distanceKm,
        BigDecimal pricePerKg,
        BigDecimal grossValue,
        BigDecimal transportCost,
        BigDecimal netReturn,
        BigDecimal reliability,
        BigDecimal quantityFit,
        boolean quantityCompatible,
        boolean poolingSuitable,
        BigDecimal minQuantityKg,
        BigDecimal score,
        String explanation
) {
}
