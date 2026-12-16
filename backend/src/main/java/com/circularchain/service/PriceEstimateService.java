package com.circularchain.service;

import com.circularchain.dto.PriceDtos;
import com.circularchain.entity.HandoverStatus;
import com.circularchain.entity.Material;
import com.circularchain.exception.ApiException;
import com.circularchain.matching.Money;
import com.circularchain.repository.HandoverRepository;
import com.circularchain.repository.MaterialRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Explainable price intelligence.
 *
 * <p>Priority order:</p>
 * <ol>
 *   <li>Verified completed transactions for the material, when there are enough.</li>
 *   <li>Sourced market records, clearly labelled with their window and sources.</li>
 *   <li>Insufficient data. No range is invented.</li>
 * </ol>
 *
 * <p>This is a reference only. It never writes a handover price and never
 * becomes the agreed transaction amount.</p>
 */
@Service
public class PriceEstimateService {

    public static final String DISCLAIMER =
            "This is a reference estimate, not an offer and not a final price. "
                    + "The collector and the recycler agree the final amount themselves.";

    private final MaterialRepository materialRepository;
    private final HandoverRepository handoverRepository;
    private final PriceStatsService priceStatsService;

    public PriceEstimateService(MaterialRepository materialRepository,
                                HandoverRepository handoverRepository,
                                PriceStatsService priceStatsService) {
        this.materialRepository = materialRepository;
        this.handoverRepository = handoverRepository;
        this.priceStatsService = priceStatsService;
    }

    @Transactional(readOnly = true)
    public PriceDtos.PriceEstimateResponse estimate(Long materialId, String city, BigDecimal weightKg) {
        Material material = materialRepository.findById(materialId)
                .orElseThrow(() -> ApiException.notFound("Material not found"));

        PriceDtos.PriceStatsResponse sourced = priceStatsService.calculate(materialId, city, null);
        // confirmedAt is an Instant, so the window bound must be one too.
        Instant from = Instant.now().minus(365, ChronoUnit.DAYS);
        List<Object[]> rows = handoverRepository.findCompletedPricesForMaterial(
                materialId, HandoverStatus.COMPLETED, from);

        List<BigDecimal> verified = new ArrayList<>();
        Instant latestVerified = null;
        for (Object[] row : rows) {
            BigDecimal price = (BigDecimal) row[0];
            Instant at = (Instant) row[1];
            if (price != null && price.signum() > 0) {
                verified.add(price);
                if (at != null && (latestVerified == null || at.isAfter(latestVerified))) {
                    latestVerified = at;
                }
            }
        }
        verified.sort(Comparator.naturalOrder());

        boolean hasSourced = sourced.available();
        boolean enoughVerified = verified.size() >= 3;

        if (enoughVerified) {
            BigDecimal lower = PriceStatsService.percentile(verified, 0.25);
            BigDecimal upper = PriceStatsService.percentile(verified, 0.75);
            BigDecimal midpoint = Money.round(lower.add(upper)
                    .divide(BigDecimal.valueOf(2), 4, RoundingMode.HALF_UP));
            String confidence = verified.size() >= 10 ? "HIGH" : "MEDIUM";
            List<String> provenance = new ArrayList<>();
            provenance.add("VERIFIED_TRANSACTIONS: " + verified.size()
                    + " completed handovers for this material in the last 365 days.");
            if (hasSourced) {
                provenance.add("SOURCED_MARKET: " + sourced.sampleCount()
                        + " sourced price records in the last " + sourced.windowDays() + " days.");
            }
            return new PriceDtos.PriceEstimateResponse(
                    material.getId(), material.getName(), "INR per kg",
                    true, "OK", "VERIFIED_TRANSACTIONS", confidence,
                    lower, upper, midpoint,
                    verified.size(), sourced.sampleCount(),
                    latestVerified == null ? null
                            : latestVerified.atZone(ZoneOffset.UTC).toLocalDate(),
                    sourced.windowDays(), weightKg,
                    explanation(material.getName(), verified.size(), sourced, weightKg, true),
                    DISCLAIMER, provenance, false,
                    sourced.lowerPrice(), sourced.upperPrice(), true);
        }

        if (hasSourced) {
            List<String> provenance = new ArrayList<>();
            provenance.add("SOURCED_MARKET: " + sourced.sampleCount()
                    + " sourced records over " + sourced.windowDays() + " days.");
            for (PriceDtos.SourceInfo source : sourced.sources()) {
                provenance.add(source.source() + ": " + source.recordCount()
                        + " records, last dated " + source.lastDate() + ".");
            }
            if (!verified.isEmpty()) {
                provenance.add("VERIFIED_TRANSACTIONS: only " + verified.size()
                        + " completed handovers; too few for a verified range.");
            }
            return new PriceDtos.PriceEstimateResponse(
                    material.getId(), material.getName(), "INR per kg",
                    true, "OK", "SOURCED_MARKET",
                    sourced.reliable() ? "MEDIUM" : "LOW",
                    sourced.lowerPrice(), sourced.upperPrice(), sourced.midpoint(),
                    verified.size(), sourced.sampleCount(),
                    sourced.sources().stream()
                            .map(PriceDtos.SourceInfo::lastDate)
                            .filter(java.util.Objects::nonNull)
                            .max(LocalDate::compareTo)
                            .orElse(null),
                    sourced.windowDays(), weightKg,
                    explanation(material.getName(), verified.size(), sourced, weightKg, false),
                    DISCLAIMER, provenance, false,
                    sourced.lowerPrice(), sourced.upperPrice(), true);
        }

        return new PriceDtos.PriceEstimateResponse(
                material.getId(), material.getName(), "INR per kg",
                false, "INSUFFICIENT_DATA", "INSUFFICIENT_DATA", "NONE",
                null, null, null,
                verified.size(), 0, null,
                sourced.windowDays(), weightKg,
                "There are not enough verified transactions or sourced records for "
                        + material.getName() + ". No price range is shown. Ask recyclers for a quote.",
                DISCLAIMER,
                List.of("No verified completed handovers for this material.",
                        "No sourced market records in the last 90 days."),
                false, null, null, true);
    }

    private String explanation(String material, int verifiedCount,
                               PriceDtos.PriceStatsResponse sourced,
                               BigDecimal weightKg, boolean verifiedPrimary) {
        StringBuilder text = new StringBuilder();
        if (verifiedPrimary) {
            text.append("Based on ").append(verifiedCount)
                    .append(" completed handovers for ").append(material)
                    .append(", using the 25th to 75th percentile of the agreed price per kg.");
        } else {
            text.append("Based on ").append(sourced.sampleCount())
                    .append(" sourced price records for ").append(material)
                    .append(" over ").append(sourced.windowDays()).append(" days.");
        }
        text.append(verifiedPrimary
                ? " Verified transactions are used because at least three exist."
                : " Verified transactions are not used because fewer than three exist.");
        if (weightKg != null && weightKg.signum() > 0) {
            text.append(" The estimate is per kg; your lot weighs ")
                    .append(weightKg.stripTrailingZeros().toPlainString())
                    .append(" kg. Multiply by the agreed per-kg price for the total.");
        }
        text.append(" Simulated demo prices are excluded. This value never becomes the final price automatically.");
        return text.toString();
    }
}
