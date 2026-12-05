package com.circularchain.dto;

import java.math.BigDecimal;
import java.util.List;

public final class MatchDtos {

    private MatchDtos() {
    }

    public record MatchResponse(
            Long recyclerId,
            String name,
            String city,
            String phone,
            String authorizationNo,
            BigDecimal distanceKm,
            BigDecimal pricePerKg,
            BigDecimal grossValue,
            BigDecimal transportCost,
            BigDecimal netReturn,
            BigDecimal reliability,
            boolean quantityCompatible,
            boolean poolingSuitable,
            BigDecimal minQuantityKg,
            BigDecimal score,
            String explanation
    ) {
    }

    public record MatchCriteria(
            BigDecimal costPerKm,
            BigDecimal roadFactor,
            BigDecimal maxDistanceKm,
            BigDecimal weightNetReturn,
            BigDecimal weightReliability,
            BigDecimal weightQuantityFit
    ) {
    }

    public record MatchesResponse(
            Long lotId,
            boolean locationAvailable,
            String message,
            BigDecimal estimatedWeightKg,
            List<String> materialNames,
            MatchCriteria criteria,
            List<MatchResponse> matches
    ) {
    }
}
