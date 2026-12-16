package com.circularchain.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class PriceDtos {

    private PriceDtos() {
    }

    public record PricePoint(LocalDate date, BigDecimal pricePerKg) {
    }

    /**
     * A clearly-labelled demo price. These are NEVER part of the market range;
     * they are returned separately so the interface can show that demo data
     * exists without pretending it is real market information.
     */
    public record DemoPricePoint(LocalDate date, BigDecimal pricePerKg, String location, String source) {
    }

    public record SourceInfo(String source, LocalDate lastDate, int recordCount) {
    }

    /**
     * @param available  at least one SOURCED record exists in the window
     * @param reliable   at least minRecords SOURCED records exist (range is trustworthy)
     * @param trend      UP / FLAT / DOWN, or UNKNOWN when data is insufficient
     */
    public record PriceStatsResponse(
            Long materialId,
            String materialName,
            String unit,
            boolean available,
            boolean reliable,
            String message,
            BigDecimal lowerPrice,
            BigDecimal upperPrice,
            BigDecimal midpoint,
            BigDecimal averagePrice,
            String trend,
            BigDecimal trendPercent,
            int sampleCount,
            int windowDays,
            LocalDate windowFrom,
            LocalDate windowTo,
            String location,
            List<SourceInfo> sources,
            List<PricePoint> history,
            BigDecimal offer,
            BigDecimal offerDeviationPercent,
            boolean offerBelowMarket,
            String offerMessage,
            int simulatedRecordCount,
            BigDecimal lowOfferThresholdPercent,
            List<DemoPricePoint> demoSamples,
            String demoNote,
                        String disclaimer
    ) {
    }

    /**
     * Phase 8D estimate with explicit provenance.
     *
     * @param sourceType VERIFIED_TRANSACTIONS, SOURCED_MARKET or INSUFFICIENT_DATA
     * @param confidence HIGH, MEDIUM, LOW or NONE
     * @param neverFinalPrice always true: the parties agree the real price
     */
    public record PriceEstimateResponse(
            Long materialId,
            String materialName,
            String unit,
            boolean available,
            String status,
            String sourceType,
            String confidence,
            BigDecimal lowerPrice,
            BigDecimal upperPrice,
            BigDecimal midpoint,
            int verifiedSampleCount,
            int sourcedSampleCount,
            LocalDate lastUpdated,
            int sourcedWindowDays,
            BigDecimal lotWeightKg,
            String explanation,
            String disclaimer,
            List<String> provenance,
            boolean modelPredicted,
            BigDecimal referenceLowerPrice,
            BigDecimal referenceUpperPrice,
            boolean neverFinalPrice
    ) {
    }
}
