package com.circularchain.service;

import com.circularchain.dto.PriceDtos;
import com.circularchain.entity.HandoverStatus;
import com.circularchain.entity.Material;
import com.circularchain.repository.HandoverRepository;
import com.circularchain.repository.MaterialRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PriceEstimateServiceTest {

    private MaterialRepository materialRepository;
    private HandoverRepository handoverRepository;
    private PriceStatsService priceStatsService;
    private PriceEstimateService service;

    @BeforeEach
    void setUp() {
        materialRepository = mock(MaterialRepository.class);
        handoverRepository = mock(HandoverRepository.class);
        priceStatsService = mock(PriceStatsService.class);
        service = new PriceEstimateService(materialRepository, handoverRepository, priceStatsService);

        Material material = new Material();
        material.setId(1L);
        material.setCode("PCB");
        material.setName("PCB");
        when(materialRepository.findById(1L)).thenReturn(Optional.of(material));
    }

    @Test
    void doesNotInventARangeWithoutData() {
        PriceDtos.PriceStatsResponse sourced = mock(PriceDtos.PriceStatsResponse.class);
        when(sourced.available()).thenReturn(false);
        when(sourced.sampleCount()).thenReturn(0);
        when(priceStatsService.calculate(eq(1L), any(), any())).thenReturn(sourced);
        when(handoverRepository.findCompletedPricesForMaterial(
                eq(1L), eq(HandoverStatus.COMPLETED), any(Instant.class)))
                .thenReturn(List.of());

        PriceDtos.PriceEstimateResponse result = service.estimate(1L, "Coimbatore", null);

        assertThat(result.available()).isFalse();
        assertThat(result.sourceType()).isEqualTo("INSUFFICIENT_DATA");
        assertThat(result.lowerPrice()).isNull();
        assertThat(result.upperPrice()).isNull();
        assertThat(result.midpoint()).isNull();
        assertThat(result.neverFinalPrice()).isTrue();
        assertThat(result.modelPredicted()).isFalse();
    }

    @Test
    void prefersVerifiedTransactionsWhenAtLeastThreeExist() {
        PriceDtos.PriceStatsResponse sourced = mock(PriceDtos.PriceStatsResponse.class);
        when(sourced.available()).thenReturn(true);
        when(sourced.sampleCount()).thenReturn(8);
        when(sourced.windowDays()).thenReturn(30);
        when(priceStatsService.calculate(eq(1L), any(), any())).thenReturn(sourced);
        Instant now = Instant.now();
        when(handoverRepository.findCompletedPricesForMaterial(
                eq(1L), eq(HandoverStatus.COMPLETED), any(Instant.class)))
                .thenReturn(List.of(
                        new Object[]{new BigDecimal("100.00"), now},
                        new Object[]{new BigDecimal("110.00"), now},
                        new Object[]{new BigDecimal("120.00"), now},
                        new Object[]{new BigDecimal("130.00"), now}));

        PriceDtos.PriceEstimateResponse result = service.estimate(1L, null, new BigDecimal("12"));

        assertThat(result.available()).isTrue();
        assertThat(result.sourceType()).isEqualTo("VERIFIED_TRANSACTIONS");
        assertThat(result.verifiedSampleCount()).isEqualTo(4);
        assertThat(result.confidence()).isEqualTo("MEDIUM");
        assertThat(result.lowerPrice()).isNotNull();
        assertThat(result.upperPrice()).isNotNull();
        assertThat(result.midpoint()).isNotNull();
        assertThat(result.explanation()).contains("12 kg");
        assertThat(result.sourcedWindowDays()).isEqualTo(30);
        assertThat(result.lotWeightKg()).isEqualByComparingTo("12");
        assertThat(result.neverFinalPrice()).isTrue();
    }

    @Test
    void fallsBackToSourcedMarketWithClearProvenance() {
        PriceDtos.PriceStatsResponse sourced = mock(PriceDtos.PriceStatsResponse.class);
        when(sourced.available()).thenReturn(true);
        when(sourced.reliable()).thenReturn(true);
        when(sourced.sampleCount()).thenReturn(7);
        when(sourced.windowDays()).thenReturn(30);
        when(sourced.lowerPrice()).thenReturn(new BigDecimal("90.00"));
        when(sourced.upperPrice()).thenReturn(new BigDecimal("120.00"));
        when(sourced.midpoint()).thenReturn(new BigDecimal("105.00"));
        when(sourced.sources()).thenReturn(List.of(
                new PriceDtos.SourceInfo("Dealer sheet", LocalDate.now(), 7)));
        when(priceStatsService.calculate(eq(1L), any(), any())).thenReturn(sourced);
        when(handoverRepository.findCompletedPricesForMaterial(
                eq(1L), eq(HandoverStatus.COMPLETED), any(Instant.class)))
                .thenReturn(List.of());

        PriceDtos.PriceEstimateResponse result = service.estimate(1L, "Coimbatore", null);

        assertThat(result.sourceType()).isEqualTo("SOURCED_MARKET");
        assertThat(result.confidence()).isEqualTo("MEDIUM");
        assertThat(result.provenance()).anyMatch(line -> line.contains("Dealer sheet"));
        assertThat(result.modelPredicted()).isFalse();
    }
}
