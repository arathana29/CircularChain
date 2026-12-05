package com.circularchain.matching;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class RecyclerMatcherTest {

    private final RecyclerMatcher matcher = new RecyclerMatcher();
    private final MatchConfig config = MatchConfig.defaults();

    private Recycler recycler(long id, boolean authorized, double lat, double lng,
                              String price, String minQty) {
        return new Recycler(id, "R" + id,
                BigDecimal.valueOf(lat), BigDecimal.valueOf(lng),
                true, authorized, new BigDecimal("0.800"), new BigDecimal(minQty),
                Set.of(DemoData.PCB), Map.of(DemoData.PCB, new BigDecimal(price)));
    }

    @Test
    void haversineDistanceIsReasonable() {
        // Coimbatore to Chennai is roughly 430 km straight line.
        double km = Geo.haversineKm(11.0168, 76.9558, 13.0827, 80.2707);
        assertThat(km).isBetween(400.0, 460.0);
        assertThat(Geo.roadKm(11.0168, 76.9558, 13.0827, 80.2707, 1.3))
                .isGreaterThan(km);
    }

    @Test
    void filtersUnverifiedAndWrongMaterialRecyclers() {
        var lot = new Lot(1L, List.of(new Lot.Line(DemoData.PCB, new BigDecimal("12"))),
                new BigDecimal("11.0168"), new BigDecimal("76.9558"));
        var results = matcher.rank(
                List.of(recycler(1, true, 11.05, 77.00, "210", "5"),
                        recycler(2, false, 11.01, 76.96, "400", "0")),
                lot, config);

        assertThat(results).hasSize(1);
        assertThat(results.get(0).recyclerId()).isEqualTo(1L);
    }

    @Test
    void ranksHigherNetReturnFirstWhenReliabilityIsEqual() {
        var lot = new Lot(1L, List.of(new Lot.Line(DemoData.PCB, new BigDecimal("10"))),
                new BigDecimal("11.0168"), new BigDecimal("76.9558"));
        var results = matcher.rank(
                List.of(recycler(1, true, 11.020, 76.960, "200", "0"),
                        recycler(2, true, 11.021, 76.961, "260", "0")),
                lot, config);

        assertThat(results).hasSize(2);
        assertThat(results.get(0).recyclerId()).isEqualTo(2L);
        assertThat(results.get(0).netReturn()).isGreaterThan(results.get(1).netReturn());
    }

    @Test
    void netReturnSubtractsRoadDistanceCost() {
        var lot = new Lot(1L, List.of(new Lot.Line(DemoData.PCB, new BigDecimal("10"))),
                new BigDecimal("11.0168"), new BigDecimal("76.9558"));
        var results = matcher.rank(List.of(recycler(1, true, 11.05, 77.00, "200", "0")), lot, config);

        MatchResult result = results.get(0);
        BigDecimal expectedGross = new BigDecimal("2000.00");
        assertThat(result.grossValue()).isEqualByComparingTo(expectedGross);
        assertThat(result.transportCost()).isGreaterThan(BigDecimal.ZERO);
        assertThat(result.netReturn())
                .isEqualByComparingTo(result.grossValue().subtract(result.transportCost()));
    }

    @Test
    void lotBelowMinimumIsFlaggedForPoolingNotRejected() {
        var lot = new Lot(1L, List.of(new Lot.Line(DemoData.PCB, new BigDecimal("5"))),
                new BigDecimal("11.0168"), new BigDecimal("76.9558"));
        var results = matcher.rank(List.of(recycler(1, true, 11.02, 76.97, "200", "50")), lot, config);

        assertThat(results).hasSize(1);
        assertThat(results.get(0).poolingSuitable()).isTrue();
        assertThat(results.get(0).quantityCompatible()).isFalse();
        assertThat(results.get(0).quantityFit()).isBetween(BigDecimal.ZERO, BigDecimal.ONE);
        assertThat(results.get(0).explanation()).contains("pooling");
    }

    @Test
    void scoreStaysWithinZeroToHundred() {
        var lot = new Lot(1L, List.of(new Lot.Line(DemoData.PCB, new BigDecimal("12"))),
                new BigDecimal("11.0168"), new BigDecimal("76.9558"));
        var results = matcher.rank(DemoData.sampleRecyclers(), lot, config);

        assertThat(results).isNotEmpty();
        assertThat(results).allSatisfy(result -> {
            assertThat(result.score()).isBetween(BigDecimal.ZERO, new BigDecimal("100"));
            assertThat(result.explanation()).isNotBlank();
        });
    }

    @Test
    void missingLocationProducesNoMatches() {
        var lot = new Lot(1L, List.of(new Lot.Line(DemoData.PCB, new BigDecimal("12"))), null, null);
        assertThat(matcher.rank(DemoData.sampleRecyclers(), lot, config)).isEmpty();
    }

    @Test
    void recyclerWithoutPriceForMaterialIsExcluded() {
        var noPrice = new Recycler(9L, "NoPrice",
                new BigDecimal("11.02"), new BigDecimal("76.97"),
                true, true, new BigDecimal("0.9"), BigDecimal.ZERO,
                Set.of(DemoData.PCB), Map.of());
        var lot = new Lot(1L, List.of(new Lot.Line(DemoData.PCB, new BigDecimal("10"))),
                new BigDecimal("11.0168"), new BigDecimal("76.9558"));
        assertThat(matcher.rank(List.of(noPrice), lot, config)).isEmpty();
    }
}
