package com.circularchain.service;

import com.circularchain.config.CircularChainProperties;
import com.circularchain.dto.MatchDtos;
import com.circularchain.entity.Lot;
import com.circularchain.entity.LotItem;
import com.circularchain.entity.Recycler;
import com.circularchain.exception.ApiException;
import com.circularchain.matching.MatchConfig;
import com.circularchain.matching.MatchResult;
import com.circularchain.matching.RecyclerMatcher;
import com.circularchain.repository.LotRepository;
import com.circularchain.repository.RecyclerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Connects database entities to the plain-Java {@link RecyclerMatcher}.
 * This class contains only adaptation - no ranking logic of its own.
 */
@Service
public class MatchingService {

    private final LotRepository lotRepository;
    private final RecyclerRepository recyclerRepository;
    private final CircularChainProperties properties;
    private final RecyclerMatcher matcher = new RecyclerMatcher();

    public MatchingService(LotRepository lotRepository,
                           RecyclerRepository recyclerRepository,
                           CircularChainProperties properties) {
        this.lotRepository = lotRepository;
        this.recyclerRepository = recyclerRepository;
        this.properties = properties;
    }

    @Transactional(readOnly = true)
    public MatchDtos.MatchesResponse matches(Long lotId, Long collectorId) {
        Lot lot = lotRepository.findById(lotId)
                .orElseThrow(() -> ApiException.notFound("Lot not found"));
        if (!lot.getCollector().getId().equals(collectorId)) {
            throw ApiException.notFound("Lot not found");
        }

        MatchConfig config = config();
        MatchDtos.MatchCriteria criteria = new MatchDtos.MatchCriteria(
                config.costPerKm(), config.roadFactor(), config.maxDistanceKm(),
                config.weightNetReturn(), config.weightReliability(), config.weightQuantityFit());

        List<String> materialNames = lot.getItems().stream()
                .map(item -> item.getMaterial().getName())
                .distinct()
                .toList();

        if (lot.getLatitude() == null || lot.getLongitude() == null) {
            return new MatchDtos.MatchesResponse(lot.getId(), false,
                    "Add a location to this lot to compare recyclers by distance and transport cost.",
                    lot.getEstimatedWeightKg(), materialNames, criteria, List.of());
        }

        List<com.circularchain.matching.Lot.Line> lines = lot.getItems().stream()
                .map(item -> new com.circularchain.matching.Lot.Line(
                        item.getMaterial().getId(), item.getEstimatedWeightKg()))
                .toList();

        com.circularchain.matching.Lot matchLot = new com.circularchain.matching.Lot(
                lot.getId(), lines, lot.getLatitude(), lot.getLongitude());

        List<Recycler> recyclers = recyclerRepository.findByActiveTrueAndAuthorizedTrue();
        Map<Long, Recycler> byId = recyclers.stream()
                .collect(Collectors.toMap(Recycler::getId, Function.identity()));

        List<com.circularchain.matching.Recycler> candidates = recyclers.stream()
                .map(this::toMatchingRecycler)
                .toList();

        List<MatchResult> ranked = matcher.rank(candidates, matchLot, config);

        List<MatchDtos.MatchResponse> matches = ranked.stream()
                .map(result -> {
                    Recycler entity = byId.get(result.recyclerId());
                    return new MatchDtos.MatchResponse(
                            result.recyclerId(),
                            result.recyclerName(),
                            entity == null ? null : entity.getCity(),
                            entity == null ? null : entity.getPhone(),
                            entity == null ? null : entity.getAuthorizationNo(),
                            result.distanceKm(),
                            result.pricePerKg(),
                            result.grossValue(),
                            result.transportCost(),
                            result.netReturn(),
                            result.reliability(),
                            result.quantityCompatible(),
                            result.poolingSuitable(),
                            result.minQuantityKg(),
                            result.score(),
                            result.explanation());
                })
                .toList();

        String message = matches.isEmpty()
                ? "No authorised recycler currently accepts this material with a published price within "
                + config.maxDistanceKm().toPlainString() + " km."
                : "Ranked by estimated net return, reliability and quantity fit.";

        return new MatchDtos.MatchesResponse(lot.getId(), true, message,
                lot.getEstimatedWeightKg(), materialNames, criteria, matches);
    }

    public MatchConfig config() {
        CircularChainProperties.Matching m = properties.getMatching();
        return new MatchConfig(
                m.getCostPerKm(), m.getRoadFactor(), m.getWeightNetReturn(),
                m.getWeightReliability(), m.getWeightQuantityFit(), m.getMaxDistanceKm());
    }

    /** Adapter: entity -> plain ranking object. */
    private com.circularchain.matching.Recycler toMatchingRecycler(Recycler entity) {
        Map<Long, BigDecimal> prices = new HashMap<>();
        entity.getMaterials().forEach(link -> {
            if (link.getPricePerKg() != null) {
                prices.put(link.getMaterial().getId(), link.getPricePerKg());
            }
        });
        return new com.circularchain.matching.Recycler(
                entity.getId(),
                entity.getName(),
                entity.getLatitude(),
                entity.getLongitude(),
                entity.isActive(),
                entity.isAuthorized(),
                entity.getReliability(),
                entity.getMinQuantityKg(),
                entity.getMaterials().stream().map(link -> link.getMaterial().getId()).collect(Collectors.toSet()),
                prices);
    }

    /** Weighted average price a recycler would pay for this lot, or null. */
    public BigDecimal priceForLot(Recycler recycler, Lot lot) {
        BigDecimal total = BigDecimal.ZERO;
        for (LotItem item : lot.getItems()) {
            BigDecimal price = recycler.priceFor(item.getMaterial().getId());
            if (price == null) {
                return null;
            }
            total = total.add(price.multiply(item.getEstimatedWeightKg()));
        }
        return com.circularchain.matching.Money.round(total);
    }
}
