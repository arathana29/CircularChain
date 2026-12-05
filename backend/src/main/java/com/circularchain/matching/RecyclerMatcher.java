package com.circularchain.matching;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The ranking algorithm, kept as plain Java so it can be unit tested and
 * reused without a database or Spring context.
 *
 * <h2>Hard filters (a recycler must pass all of them)</h2>
 * <ol>
 *   <li>active</li>
 *   <li>authorized by an administrator</li>
 *   <li>accepts every material in the lot</li>
 *   <li>has a price for every material in the lot</li>
 *   <li>within {@code maxDistanceKm}</li>
 * </ol>
 *
 * <h2>Score</h2>
 * <pre>
 * net return   = pricePerKg * totalWeight - roadDistanceKm * costPerKm
 * score        = 100 * (0.55 * netFactor + 0.25 * reliability + 0.20 * quantityFit)
 * </pre>
 *
 * <h2>Normalisation</h2>
 * <ul>
 *   <li><b>netFactor</b>: min-max across the eligible candidates,
 *       {@code (net - minNet) / (maxNet - minNet)}. When every candidate has the
 *       same net return the factor is 0.5 for all of them, so an equal choice is
 *       not distorted by an artificial 0 or 1.</li>
 *   <li><b>reliability</b>: already stored as 0..1 and clamped to that range.</li>
 *   <li><b>quantityFit</b>: 1 when the lot meets the recycler's minimum
 *       (or the recycler has no minimum); otherwise {@code weight / minimum},
 *       clamped to 0..1. A lot below the minimum is never rejected, only
 *       flagged as suitable for pooling.</li>
 * </ul>
 */
public final class RecyclerMatcher {

    public List<MatchResult> rank(List<Recycler> recyclers, Lot lot, MatchConfig config) {
        if (lot == null || recyclers == null) {
            return List.of();
        }
        if (!lot.hasLocation()) {
            // Distance cannot be estimated without coordinates.
            return List.of();
        }

        List<Candidate> candidates = new ArrayList<>();
        for (Recycler recycler : recyclers) {
            Candidate candidate = evaluate(recycler, lot, config);
            if (candidate != null) {
                candidates.add(candidate);
            }
        }
        if (candidates.isEmpty()) {
            return List.of();
        }

        BigDecimal minNet = candidates.stream().map(c -> c.net).min(Comparator.naturalOrder()).orElse(BigDecimal.ZERO);
        BigDecimal maxNet = candidates.stream().map(c -> c.net).max(Comparator.naturalOrder()).orElse(BigDecimal.ZERO);
        BigDecimal spread = maxNet.subtract(minNet);

        List<MatchResult> results = new ArrayList<>(candidates.size());
        for (Candidate c : candidates) {
            double netFactor = spread.signum() == 0
                    ? 0.5
                    : c.net.subtract(minNet).divide(spread, 6, RoundingMode.HALF_UP).doubleValue();
            double reliability = Money.clamp(c.reliability, BigDecimal.ZERO, BigDecimal.ONE).doubleValue();
            double quantityFit = c.quantityFit.doubleValue();

            double score = 100.0 * (
                    config.weightNetReturn().doubleValue() * netFactor
                            + config.weightReliability().doubleValue() * reliability
                            + config.weightQuantityFit().doubleValue() * quantityFit);

            results.add(new MatchResult(
                    c.recycler.id(),
                    c.recycler.name(),
                    c.distanceKm,
                    c.pricePerKg,
                    c.gross,
                    c.transport,
                    c.net,
                    c.reliability,
                    c.quantityFit,
                    c.quantityCompatible,
                    c.poolingSuitable,
                    c.minQuantityKg,
                    BigDecimal.valueOf(score).setScale(2, RoundingMode.HALF_UP),
                    null));
        }

        results.sort(Comparator
                .comparing(MatchResult::score).reversed()
                .thenComparing(MatchResult::netReturn, Comparator.reverseOrder())
                .thenComparing(MatchResult::distanceKm));

        List<MatchResult> explained = new ArrayList<>(results.size());
        for (int i = 0; i < results.size(); i++) {
            MatchResult r = results.get(i);
            explained.add(new MatchResult(
                    r.recyclerId(), r.recyclerName(), r.distanceKm(), r.pricePerKg(), r.grossValue(),
                    r.transportCost(), r.netReturn(), r.reliability(), r.quantityFit(),
                    r.quantityCompatible(), r.poolingSuitable(), r.minQuantityKg(), r.score(),
                    explain(r, i == 0, lot)));
        }
        return explained;
    }

    /** Applies the hard filters and computes money values. Returns null when filtered out. */
    private Candidate evaluate(Recycler recycler, Lot lot, MatchConfig config) {
        if (!recycler.active() || !recycler.authorized()) {
            return null;
        }
        if (!recycler.acceptedMaterialIds().containsAll(lot.materialIds())) {
            return null;
        }
        for (Long materialId : lot.materialIds()) {
            if (recycler.priceFor(materialId) == null) {
                return null;
            }
        }
        if (recycler.latitude() == null || recycler.longitude() == null) {
            return null;
        }

        double straightKm = Geo.haversineKm(
                lot.latitude().doubleValue(), lot.longitude().doubleValue(),
                recycler.latitude().doubleValue(), recycler.longitude().doubleValue());
        double roadKm = straightKm * config.roadFactor().doubleValue();
        if (roadKm > config.maxDistanceKm().doubleValue()) {
            return null;
        }
        BigDecimal distance = Geo.roundKm(roadKm);

        BigDecimal totalWeight = lot.totalWeightKg();
        BigDecimal gross = BigDecimal.ZERO;
        for (Lot.Line line : lot.lines()) {
            gross = gross.add(line.weightKg().multiply(recycler.priceFor(line.materialId())));
        }
        gross = Money.round(gross);

        BigDecimal pricePerKg = totalWeight.signum() == 0
                ? BigDecimal.ZERO
                : gross.divide(totalWeight, 2, RoundingMode.HALF_UP);

        BigDecimal transport = Money.round(distance.multiply(config.costPerKm()));
        BigDecimal net = Money.round(gross.subtract(transport));

        BigDecimal minQty = recycler.minQuantityKg() == null ? BigDecimal.ZERO : recycler.minQuantityKg();
        boolean compatible = minQty.signum() == 0 || totalWeight.compareTo(minQty) >= 0;
        boolean pooling = !compatible;
        BigDecimal quantityFit = compatible
                ? BigDecimal.ONE
                : MarketMath.clampFraction(totalWeight.divide(minQty, 6, RoundingMode.HALF_UP));

        BigDecimal reliability = Money.clamp(
                recycler.reliability() == null ? BigDecimal.ZERO : recycler.reliability(),
                BigDecimal.ZERO, BigDecimal.ONE);

        return new Candidate(recycler, distance, pricePerKg, gross, transport, net,
                reliability, quantityFit, compatible, pooling, minQty);
    }

    private String explain(MatchResult r, boolean best, Lot lot) {
        StringBuilder sb = new StringBuilder();
        if (best) {
            sb.append("Best match: ");
        }
        sb.append(String.format(
                "estimated net return of Rs %s after Rs %s transport, about %s km away (road estimate), "
                        + "pays about Rs %s per kg",
                r.netReturn().toPlainString(), r.transportCost().toPlainString(),
                r.distanceKm().toPlainString(), r.pricePerKg().toPlainString()));
        sb.append(String.format(", reliability %d%%", Math.round(r.reliability().doubleValue() * 100)));
        if (r.poolingSuitable()) {
            sb.append(String.format(
                    ". This lot is below the recycler minimum of %s kg, so it is marked as suitable for pooling",
                    r.minQuantityKg().stripTrailingZeros().toPlainString()));
        }
        sb.append('.');
        return sb.toString();
    }

    private record Candidate(
            Recycler recycler,
            BigDecimal distanceKm,
            BigDecimal pricePerKg,
            BigDecimal gross,
            BigDecimal transport,
            BigDecimal net,
            BigDecimal reliability,
            BigDecimal quantityFit,
            boolean quantityCompatible,
            boolean poolingSuitable,
            BigDecimal minQuantityKg
    ) {
    }
}
