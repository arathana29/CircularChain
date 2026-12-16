package com.circularchain.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class RecyclerDtos {

    private RecyclerDtos() {
    }

    public record IncomingLotResponse(
            Long lotId,
            String status,
            List<LotDtos.LotItemView> items,
            BigDecimal estimatedWeightKg,
            String city,
            String address,
            BigDecimal latitude,
            BigDecimal longitude,
            BigDecimal distanceKm,
            BigDecimal expectedPricePerKg,
            BigDecimal estimatedValue,
            String collectorName,
            String collectorPhone,
            Instant createdAt,
            boolean selectedForThisRecycler,
            LotDtos.OfferView myOffer,
            LotDtos.HandoverView handover
    ) {
    }

    public record OfferRequest(
            @NotNull(message = "Please enter a price per kg")
            @DecimalMin(value = "0.01", message = "Price must be greater than zero")
            BigDecimal pricePerKg,
            @Size(max = 500) String note
    ) {
    }

    public record RejectRequest(
            @Size(max = 300) String reason
    ) {
    }

    /** Step one of the two-sided handover: the recycler states the final numbers. */
    public record SubmitHandoverRequest(
            @NotNull(message = "Actual weight is required")
            @DecimalMin(value = "0.01", message = "Weight must be greater than zero")
            BigDecimal actualWeightKg,

            @NotNull(message = "Final price is required")
            @DecimalMin(value = "0.01", message = "Price must be greater than zero")
            BigDecimal finalPricePerKg,

            @NotNull(message = "Payment mode is required")
            com.circularchain.entity.PaymentMode paymentMode,

            @Size(max = 300) String note
    ) {
    }

    public record HandoverResponse(
            Long handoverId,
            Long lotId,
            String lotStatus,
            String handoverStatus,
            BigDecimal actualWeightKg,
            BigDecimal finalPricePerKg,
            BigDecimal totalAmount,
            String paymentMode,
            BigDecimal newReliability,
            Long ledgerEntryId,
            BigDecimal priceDeviationPercent,
            String priceWarning,
            boolean collectorConfirmationRequired,
            Instant submittedAt
    ) {
    }

    public record MaterialPriceItem(
            @NotNull(message = "Material is required") Long materialId,
            @NotNull(message = "Price is required")
            @DecimalMin(value = "0.01", message = "Price must be greater than zero") BigDecimal pricePerKg
    ) {
    }

    public record UpdateMaterialsRequest(
            @NotNull(message = "Materials are required") List<MaterialPriceItem> materials,
            @DecimalMin(value = "0", message = "Minimum quantity cannot be negative") BigDecimal minQuantityKg
    ) {
    }

    public record RecyclerStatsResponse(
            long awaitingResponse,
            long inProgress,
            long completed,
            BigDecimal totalEarned,
            BigDecimal reliability,
            BigDecimal minQuantityKg,
            int acceptedMaterialCount
    ) {
    }

    public record MaterialPriceView(
            Long materialId,
            String code,
            String name,
            BigDecimal pricePerKg
    ) {
    }

    /** One handover from the authenticated recycler's own history. */
    public record RecyclerTransactionResponse(
            Long handoverId,
            Long lotId,
            String lotStatus,
            String collectorName,
            String materialNames,
            BigDecimal actualWeightKg,
            BigDecimal finalPricePerKg,
            BigDecimal totalAmount,
            String paymentMode,
            String handoverStatus,
            Instant submittedAt,
            Instant confirmedAt,
            Instant collectorConfirmedAt,
            PaymentDtos.PaymentView payment
    ) {
    }

    public record RecyclerProfileResponse(
            Long id,
            String name,
            String phone,
            String authorizationNo,
            String city,
            boolean authorized,
            boolean active,
            BigDecimal reliability,
            BigDecimal minQuantityKg,
            List<String> materialCodes,
            List<MaterialPriceView> materialPrices
    ) {
    }
}
