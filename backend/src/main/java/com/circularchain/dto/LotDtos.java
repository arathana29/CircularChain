package com.circularchain.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class LotDtos {

    private LotDtos() {
    }

    /**
     * predictedLabel / predictedConfidence are accepted for backward
     * compatibility only. They are stored as a CLIENT_SUGGESTION, never as an
     * authoritative model prediction, and never overwrite the chosen material.
     */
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
            @Size(max = 120) String district,
            @Size(max = 120) String state,
            @Size(max = 300) String photoPath,
            @Size(max = 500) String notes,
            String predictedLabel,
            BigDecimal predictedConfidence
    ) {
    }

    /** Safe collector edit: only allowed before any recycler or financial activity. */
    public record EditLotRequest(
            @NotNull(message = "Please choose a material") Long materialId,
            @NotNull(message = "Please enter the weight")
            @DecimalMin(value = "0.10", message = "Weight must be at least 0.1 kg")
            @DecimalMax(value = "5000.00", message = "Weight must be 5000 kg or less")
            BigDecimal estimatedWeightKg,
            @DecimalMin(value = "-90") @DecimalMax(value = "90") BigDecimal latitude,
            @DecimalMin(value = "-180") @DecimalMax(value = "180") BigDecimal longitude,
            @Size(max = 300) String address,
            @Size(max = 120) String city,
            @Size(max = 120) String district,
            @Size(max = 120) String state,
            @Size(max = 500) String notes,
            @Size(max = 300) String reason,
            @NotNull(message = "The lot version is required") @Min(0) Integer expectedVersion,
            @NotNull(message = "An edit request id is required") UUID requestId,
            Boolean confirmMaterialChange
    ) {
    }

    public record SelectRecyclerRequest(
            @NotNull(message = "Please choose a recycler") Long recyclerId
    ) {
    }

    /** Step two of the two-sided handover: the collector confirms the numbers. */
    public record ConfirmHandoverRequest(
            Boolean acceptPriceDeviation,
            @Size(max = 300) String note
    ) {
    }

    public record RejectHandoverRequest(
            @Size(max = 300) String reason
    ) {
    }

    /** Human correction of the material for one item. */
    public record CorrectMaterialRequest(
            @NotNull(message = "Please choose a material") Long materialId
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
            BigDecimal predictedConfidence,
            boolean verified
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
            Long id,
            BigDecimal actualWeightKg,
            BigDecimal finalPricePerKg,
            BigDecimal totalAmount,
            String paymentMode,
            String status,
            BigDecimal priceDeviationPercent,
            Instant submittedAt,
            String submittedBy,
            Instant collectorConfirmedAt,
            String collectorConfirmedBy,
            Instant collectorRejectedAt,
            String collectorRejectReason,
            Instant confirmedAt,
            String confirmedBy,
            boolean legacy,
            PaymentDtos.PaymentView payment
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

    public record EditHistoryView(
            Long id,
            String actorRole,
            String actorPhone,
            String reason,
            Map<String, Object> before,
            Map<String, Object> after,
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
            String district,
            String state,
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
            PriceDtos.PriceStatsResponse priceEstimate,
            boolean editable,
            String editBlockReason,
            int editVersion,
            List<EditHistoryView> editHistory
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
