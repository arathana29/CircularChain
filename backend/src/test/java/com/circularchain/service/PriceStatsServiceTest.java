package com.circularchain.service;

import com.circularchain.config.CircularChainProperties;
import com.circularchain.dto.PriceDtos;
import com.circularchain.entity.Material;
import com.circularchain.entity.PriceKind;
import com.circularchain.entity.PriceRecord;
import com.circularchain.repository.MaterialRepository;
import com.circularchain.repository.PriceRecordRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PriceStatsServiceTest {

    private PriceRecordRepository priceRepo;
    private MaterialRepository materialRepo;
    private PriceStatsService service;
    private Material material;

    @BeforeEach
    void setUp() {
        priceRepo = mock(PriceRecordRepository.class);
        materialRepo = mock(MaterialRepository.class);
        CircularChainProperties properties = new CircularChainProperties();
        service = new PriceStatsService(priceRepo, materialRepo, properties);

        material = new Material();
        material.setId(1L);
        material.setCode("PCB");
        material.setName("PCB");
        when(materialRepo.findById(1L)).thenReturn(Optional.of(material));
        when(priceRepo.findRecentAllKinds(ArgumentMatchers.anyLong(), any()))
                .thenReturn(List.of());
    }

    private PriceRecord record(String price, int daysAgo) {
        PriceRecord record = new PriceRecord();
        record.setId((long) (Math.random() * 100000));
        record.setMaterial(material);
        record.setPricePerKg(new BigDecimal(price));
        record.setKind(PriceKind.SOURCED);
        record.setLocation("Coimbatore");
        record.setSource("Test price sheet");
        record.setSourceDate(LocalDate.now().minusDays(daysAgo));
        return record;
    }

    @Test
    void percentileUsesLinearInterpolation() {
        List<BigDecimal> sorted = List.of(
                new BigDecimal("100"), new BigDecimal("110"), new BigDecimal("120"),
                new BigDecimal("130"), new BigDecimal("140"));

        assertThat(PriceStatsService.percentile(sorted, 0.25)).isEqualByComparingTo("110.00");
        assertThat(PriceStatsService.percentile(sorted, 0.75)).isEqualByComparingTo("130.00");
    }

    @Test
    void rangeMidpointAndSampleCountUseThirtyDayWindow() {
        List<PriceRecord> records = List.of(
                record("100", 2), record("110", 4), record("120", 6),
                record("130", 8), record("140", 10));

        when(priceRepo.findInWindow(eq(1L), eq(PriceKind.SOURCED), any()))
                .thenReturn(records);

        PriceDtos.PriceStatsResponse stats = service.calculate(1L, null, null);

        assertThat(stats.available()).isTrue();
        assertThat(stats.reliable()).isTrue();
        assertThat(stats.lowerPrice()).isEqualByComparingTo("110.00");
        assertThat(stats.upperPrice()).isEqualByComparingTo("130.00");
        assertThat(stats.midpoint()).isEqualByComparingTo("120.00");
        assertThat(stats.sampleCount()).isEqualTo(5);
        assertThat(stats.windowDays()).isEqualTo(30);
    }

    @Test
    void fallsBackToNinetyDayWindowWhenFewerThanFiveRecords() {
        when(priceRepo.findInWindow(eq(1L), eq(PriceKind.SOURCED), any()))
                .thenReturn(List.of(record("100", 2), record("110", 4)))
                .thenReturn(List.of(record("100", 40), record("110", 50),
                        record("120", 60), record("130", 70), record("140", 80)));

        PriceDtos.PriceStatsResponse stats = service.calculate(1L, null, null);

        assertThat(stats.windowDays()).isEqualTo(90);
        assertThat(stats.sampleCount()).isEqualTo(5);
        assertThat(stats.reliable()).isTrue();
    }

    @Test
    void reportsUnavailableWhenNoSourcedRecordsExist() {
        when(priceRepo.findInWindow(eq(1L), eq(PriceKind.SOURCED), any())).thenReturn(List.of());

        PriceDtos.PriceStatsResponse stats = service.calculate(1L, null, null);

        assertThat(stats.available()).isFalse();
        assertThat(stats.reliable()).isFalse();
        assertThat(stats.lowerPrice()).isNull();
        assertThat(stats.message()).contains("cannot be generated");
    }

    @Test
    void trendComparesOlderAndNewerHalves() {
        // Older half averages 100, newer half averages 120 -> UP ~ +20%
        List<PriceRecord> records = new ArrayList<>(List.of(
                record("100", 24), record("100", 20),
                record("120", 10), record("120", 6)));

        when(priceRepo.findInWindow(eq(1L), eq(PriceKind.SOURCED), any())).thenReturn(records);

        PriceDtos.PriceStatsResponse stats = service.calculate(1L, null, null);

        assertThat(stats.trend()).isEqualTo("UP");
        assertThat(stats.trendPercent()).isEqualByComparingTo("20.00");
    }

    @Test
    void smallDifferenceIsFlat() {
        List<PriceRecord> records = List.of(
                record("100", 24), record("100", 20),
                record("101", 10), record("101", 6));

        when(priceRepo.findInWindow(eq(1L), eq(PriceKind.SOURCED), any())).thenReturn(records);

        PriceDtos.PriceStatsResponse stats = service.calculate(1L, null, null);
        assertThat(stats.trend()).isEqualTo("FLAT");
    }

    @Test
    void offerBelowSevenPercentTriggersWarning() {
        List<PriceRecord> records = List.of(
                record("200", 2), record("200", 4), record("200", 6),
                record("200", 8), record("200", 10));

        when(priceRepo.findInWindow(eq(1L), eq(PriceKind.SOURCED), any())).thenReturn(records);

        PriceDtos.PriceStatsResponse stats = service.calculate(1L, null, new BigDecimal("180"));

        assertThat(stats.midpoint()).isEqualByComparingTo("200.00");
        assertThat(stats.offerDeviationPercent()).isEqualByComparingTo("-10.00");
        assertThat(stats.offerBelowMarket()).isTrue();
    }

    @Test
    void offerWithinRangeIsNotFlagged() {
        List<PriceRecord> records = List.of(
                record("200", 2), record("200", 4), record("200", 6),
                record("200", 8), record("200", 10));

        when(priceRepo.findInWindow(eq(1L), eq(PriceKind.SOURCED), any())).thenReturn(records);

        PriceDtos.PriceStatsResponse stats = service.calculate(1L, null, new BigDecimal("196"));
        assertThat(stats.offerBelowMarket()).isFalse();
        assertThat(stats.offerMessage()).contains("reasonable");
    }
}
