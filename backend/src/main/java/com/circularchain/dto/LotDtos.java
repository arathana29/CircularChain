package com.circularchain.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class LotDtos {

    private LotDtos() {
    }

    public record CreateLotRequest(
            @NotNull(message = "clientUuid is required for duplicate protection") UUID clientUuid,
            @NotNull(message = "Please choose a material") Long materialId,
            @NotNull(message = "Please enter the weight")
            @DecimalMin(value = "0.10", message = "Weight must be at least 0.1 kg")
            BigDecimal estimatedWeightKg,
            @DecimalMin(value = "-90") @DecimalMax(value = "90") BigDecimal latitude,
            @DecimalMin(value = "-180") @DecimalMax(value = "180") BigDecimal longitude,
            @Size(max = 300) String address,
            @Size(max = 120) String city,
            @Size(max = 300) String photoPath,
            @Size(max = 500) String notes,
            String predictedLabel,
            BigDecimal predictedConfidence
    ) {
    }

    public record SelectRecyclerRequest(
            @NotNull(message = "Please choose a recycler") Long recyclerId
    ) {
    }

    public record LotItemView(
            Long id,
            Long materialId,
            String materialCode,
            String materialName,
            boolean hazardous,
            String photoPath,
            BigDecimal estimatedWeightKg,
            String predictedLabel,
            BigDecimal predictedConfidence
    ) {
    }

    public record RecyclerBrief(
            Long id,
            String name,
            String city,
            String phone,
            String authorizationNo,
            BigDecimal reliability
    ) {
    }

    public record OfferView(
            Long id,
            Long recyclerId,
            String recyclerName,
            BigDecimal pricePerKg,
            String status,
            String note,
            Instant createdAt
    ) {
    }

    public record HandoverView(
            BigDecimal actualWeightKg,
            BigDecimal finalPricePerKg,
            BigDecimal totalAmount,
            String paymentMode,
            Instant confirmedAt,
            String confirmedBy
    ) {
    }

    public record JourneyView(
            Long id,
            String status,
            String note,
            String actorRole,
            Instant createdAt
    ) {
    }

    public record LotSummary(
            Long id,
            String clientUuid,
            List<String> materialNames,
            String materialName,
            BigDecimal estimatedWeightKg,
            String status,
            String city,
            String photoPath,
            String recyclerName,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record LotDetail(
            Long id,
            String clientUuid,
            String status,
            String collectorName,
            String collectorPhone,
            String city,
            String address,
            BigDecimal latitude,
            BigDecimal longitude,
            String notes,
            BigDecimal estimatedWeightKg,
            String photoPath,
            Instant createdAt,
            Instant updatedAt,
            List<LotItemView> items,
            RecyclerBrief selectedRecycler,
            HandoverView handover,
            List<OfferView> offers,
            List<JourneyView> journey,
            PriceDtos.PriceStatsResponse priceEstimate
    ) {
    }

    /** One lot coming from the phone's offline queue. */
    public record SyncLotRequest(
            @NotNull UUID clientUuid,
            @NotNull Long materialId,
            @NotNull
            @DecimalMin(value = "0.10", message = "Weight must be at least 0.1 kg") BigDecimal estimatedWeightKg,
            @Size(max = 300) String photoPath,
            BigDecimal latitude,
            BigDecimal longitude,
            @Size(max = 300) String address,
            @Size(max = 120) String city,
            @Size(max = 500) String notes,
            String predictedLabel,
            BigDecimal predictedConfidence,
            Instant capturedAt
    ) {
    }

    public record SyncLotsRequest(
            @NotEmpty(message = "No lots to synchronise") List<SyncLotRequest> lots
    ) {
    }

    public record SyncResult(
            String clientUuid,
            boolean synced,
            Long lotId,
            String status,
            String error
    ) {
    }

    public record SyncLotsResponse(
            int synced,
            int failed,
            List<SyncResult> results
    ) {
    }
}
