package com.circularchain.service;

import com.circularchain.config.CircularChainProperties;
import com.circularchain.dto.PriceDtos;
import com.circularchain.entity.Material;
import com.circularchain.entity.PriceKind;
import com.circularchain.entity.PriceRecord;
import com.circularchain.exception.ApiException;
import com.circularchain.matching.Money;
import com.circularchain.repository.MaterialRepository;
import com.circularchain.repository.PriceRecordRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Price intelligence is rule based - deliberately not machine learning.
 *
 * <ol>
 *   <li>Take SOURCED prices for the material from the last 30 days.</li>
 *   <li>If there are fewer than {@code minRecords} (5), widen to 90 days.</li>
 *   <li>Lower = 25th percentile, upper = 75th percentile (linear interpolation).</li>
 *   <li>Midpoint = (lower + upper) / 2.</li>
 *   <li>Trend compares the older half of the sample with the newer half;
 *       a difference below the configured tolerance (2% by default) is FLAT.</li>
 * </ol>
 * SIMULATED rows are never used for any of these numbers. They are counted and
 * reported only so the interface can say that demo data exists.
 */
@Service
public class PriceStatsService {

    public static final String DISCLAIMER =
            "Estimates use SOURCED price records only. Simulated demo prices are excluded. "
                    + "Distances and transport costs are estimates, not quotations.";

    private final PriceRecordRepository priceRecordRepository;
    private final MaterialRepository materialRepository;
    private final CircularChainProperties properties;

    public PriceStatsService(PriceRecordRepository priceRecordRepository,
                             MaterialRepository materialRepository,
                             CircularChainProperties properties) {
        this.priceRecordRepository = priceRecordRepository;
        this.materialRepository = materialRepository;
        this.properties = properties;
    }

    @Transactional(readOnly = true)
    public PriceDtos.PriceStatsResponse calculate(Long materialId, String city, BigDecimal offer) {
        Material material = materialRepository.findById(materialId)
                .orElseThrow(() -> ApiException.notFound("Material not found"));

        CircularChainProperties.Pricing cfg = properties.getPricing();
        LocalDate today = LocalDate.now();

        Sample sample = selectSample(materialId, city, today, cfg);

        List<BigDecimal> prices = sample.records.stream()
                .map(PriceRecord::getPricePerKg)
                .sorted(Comparator.naturalOrder())
                .toList();

        BigDecimal lower = prices.isEmpty() ? null : percentile(prices, 0.25);
        BigDecimal upper = prices.isEmpty() ? null : percentile(prices, 0.75);
        BigDecimal midpoint = (lower == null) ? null : Money.round(lower.add(upper).divide(BigDecimal.valueOf(2), 4, RoundingMode.HALF_UP));
        BigDecimal average = prices.isEmpty() ? null
                : Money.round(prices.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                        .divide(BigDecimal.valueOf(prices.size()), 4, RoundingMode.HALF_UP));

        boolean available = !prices.isEmpty();
        boolean reliable = prices.size() >= cfg.getMinRecords();

        Trend trend = calculateTrend(sample.records, cfg.getFlatTolerancePercent());

        List<PriceRecord> simulated = priceRecordRepository
                .findRecentAllKinds(materialId, today.minusDays(cfg.getFallbackWindowDays()))
                .stream()
                .filter(record -> record.getKind() == PriceKind.SIMULATED)
                .toList();
        int simulatedCount = simulated.size();
        List<PriceDtos.DemoPricePoint> demoSamples = simulated.stream()
                .limit(12)
                .map(record -> new PriceDtos.DemoPricePoint(
                        record.getSourceDate(), record.getPricePerKg(), record.getLocation(), record.getSource()))
                .toList();
        String demoNote = simulated.isEmpty() ? null
                : "SIMULATED demo prices - not real market data. Shown only so the platform can be demonstrated. "
                + "Do not use them to agree a real transaction.";

        BigDecimal deviation = null;
        boolean belowMarket = false;
        String offerMessage = null;
        if (offer != null && midpoint != null && midpoint.signum() > 0) {
            deviation = offer.subtract(midpoint)
                    .multiply(BigDecimal.valueOf(100))
                    .divide(midpoint, 2, RoundingMode.HALF_UP);
            belowMarket = deviation.compareTo(cfg.getLowOfferThresholdPercent()) < 0;
            offerMessage = belowMarket
                    ? "This offer is " + deviation.abs().toPlainString()
                    + "% below the estimated midpoint. It is below the market range - consider negotiating."
                    : "This offer is within a reasonable range of the estimated midpoint.";
        }

        String message = buildMessage(available, reliable, prices.size(), sample.windowDays,
                sample.locationScoped ? sample.location : null, material.getName());

        return new PriceDtos.PriceStatsResponse(
                material.getId(),
                material.getName(),
                "INR per kg",
                available,
                reliable,
                message,
                lower,
                upper,
                midpoint,
                average,
                trend.direction,
                trend.percent,
                prices.size(),
                sample.windowDays,
                sample.from,
                today,
                sample.locationScoped ? sample.location : null,
                sources(sample.records),
                history(sample.records),
                offer,
                deviation,
                belowMarket,
                offerMessage,
                simulatedCount,
                cfg.getLowOfferThresholdPercent(),
                demoSamples,
                demoNote,
                DISCLAIMER);
    }

    // ------------------------------------------------------------------
    // sample selection
    // ------------------------------------------------------------------

    private record Sample(List<PriceRecord> records, int windowDays, LocalDate from,
                          boolean locationScoped, String location) {
    }

    private Sample selectSample(Long materialId, String city, LocalDate today,
                                CircularChainProperties.Pricing cfg) {
        String trimmedCity = city == null || city.isBlank() ? null : city.trim();

        // 1. Preferred: the last 30 days, scoped to the city when one was given.
        if (trimmedCity != null) {
            LocalDate from = today.minusDays(cfg.getPrimaryWindowDays());
            List<PriceRecord> scoped = priceRecordRepository
                    .findInWindowAtLocation(materialId, PriceKind.SOURCED, from, trimmedCity);
            if (scoped.size() >= cfg.getMinRecords()) {
                return new Sample(scoped, cfg.getPrimaryWindowDays(), from, true, trimmedCity);
            }
        }
        LocalDate from30 = today.minusDays(cfg.getPrimaryWindowDays());
        List<PriceRecord> primary = priceRecordRepository
                .findInWindow(materialId, PriceKind.SOURCED, from30);
        if (primary.size() >= cfg.getMinRecords()) {
            return new Sample(primary, cfg.getPrimaryWindowDays(), from30, false, trimmedCity);
        }

        // 2. Fallback: widen to 90 days (city first, then everywhere).
        LocalDate from90 = today.minusDays(cfg.getFallbackWindowDays());
        if (trimmedCity != null) {
            List<PriceRecord> scoped = priceRecordRepository
                    .findInWindowAtLocation(materialId, PriceKind.SOURCED, from90, trimmedCity);
            if (scoped.size() >= cfg.getMinRecords()) {
                return new Sample(scoped, cfg.getFallbackWindowDays(), from90, true, trimmedCity);
            }
        }
        List<PriceRecord> fallback = priceRecordRepository
                .findInWindow(materialId, PriceKind.SOURCED, from90);
        if (!fallback.isEmpty()) {
            // Below the minimum count but still real data: report it as unreliable.
            return new Sample(fallback, cfg.getFallbackWindowDays(), from90, false, trimmedCity);
        }
        // Neither window has sourced data. Fall back to the 30-day set (possibly empty).
        return new Sample(primary, cfg.getPrimaryWindowDays(), from30, false, trimmedCity);
    }

    // ------------------------------------------------------------------
    // maths
    // ------------------------------------------------------------------

    /** Linear-interpolation percentile. {@code sorted} must be ascending and non-empty. */
    public static BigDecimal percentile(List<BigDecimal> sorted, double p) {
        if (sorted == null || sorted.isEmpty()) {
            return null;
        }
        if (sorted.size() == 1) {
            return Money.round(sorted.get(0));
        }
        double index = p * (sorted.size() - 1);
        int lowerIndex = (int) Math.floor(index);
        int upperIndex = (int) Math.ceil(index);
        BigDecimal lower = sorted.get(lowerIndex);
        BigDecimal upper = sorted.get(upperIndex);
        if (lowerIndex == upperIndex) {
            return Money.round(lower);
        }
        BigDecimal fraction = BigDecimal.valueOf(index - lowerIndex);
        BigDecimal value = lower.add(upper.subtract(lower).multiply(fraction));
        return Money.round(value);
    }

    private record Trend(String direction, BigDecimal percent) {
    }

    /**
     * Splits the samples in half by date (older half vs newer half) and compares
     * their averages. Fewer than two records cannot produce a trend.
     */
    private Trend calculateTrend(List<PriceRecord> records, BigDecimal flatTolerance) {
        if (records.size() < 2) {
            return new Trend("UNKNOWN", null);
        }
        List<PriceRecord> byDate = new ArrayList<>(records);
        byDate.sort(Comparator.comparing(PriceRecord::getSourceDate).thenComparing(PriceRecord::getId));
        int half = byDate.size() / 2;
        List<PriceRecord> older = byDate.subList(0, half);
        List<PriceRecord> newer = byDate.subList(half, byDate.size());

        BigDecimal olderAvg = mean(older);
        BigDecimal newerAvg = mean(newer);
        if (olderAvg.signum() == 0) {
            return new Trend("UNKNOWN", null);
        }
        BigDecimal percent = newerAvg.subtract(olderAvg)
                .multiply(BigDecimal.valueOf(100))
                .divide(olderAvg, 2, RoundingMode.HALF_UP);

        String direction = percent.abs().compareTo(flatTolerance) < 0
                ? "FLAT"
                : (percent.signum() > 0 ? "UP" : "DOWN");
        return new Trend(direction, percent);
    }

    private BigDecimal mean(List<PriceRecord> records) {
        return records.stream()
                .map(PriceRecord::getPricePerKg)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(records.size()), 4, RoundingMode.HALF_UP);
    }

    private List<PriceDtos.SourceInfo> sources(List<PriceRecord> records) {
        Map<String, List<PriceRecord>> grouped = new LinkedHashMap<>();
        records.forEach(r -> grouped.computeIfAbsent(r.getSource(), k -> new ArrayList<>()).add(r));
        return grouped.entrySet().stream()
                .map(entry -> new PriceDtos.SourceInfo(
                        entry.getKey(),
                        entry.getValue().stream().map(PriceRecord::getSourceDate).max(LocalDate::compareTo).orElse(null),
                        entry.getValue().size()))
                .toList();
    }

    private List<PriceDtos.PricePoint> history(List<PriceRecord> records) {
        return records.stream()
                .sorted(Comparator.comparing(PriceRecord::getSourceDate))
                .limit(120)
                .map(r -> new PriceDtos.PricePoint(r.getSourceDate(), r.getPricePerKg()))
                .toList();
    }

    private String buildMessage(boolean available, boolean reliable, int count, int windowDays,
                                String location, String materialName) {
        String where = location == null ? "all recorded locations" : location;
        if (!available) {
            return "No sourced price records are available for " + materialName + " in the last "
                    + windowDays + " days. A reliable market estimate cannot be generated right now. "
                    + "Ask recyclers for a quote before agreeing to a price.";
        }
        if (!reliable) {
            return "Only " + count + " sourced price record" + (count == 1 ? "" : "s")
                    + " found for " + where + " in the last " + windowDays
                    + " days. Treat this range as indicative, not a market guarantee.";
        }
        return "Based on " + count + " sourced price records for " + where + " over the last "
                + windowDays + " days. The range shows where most recent prices sit.";
    }
}
