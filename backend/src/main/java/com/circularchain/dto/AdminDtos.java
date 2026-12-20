package com.circularchain.dto;

import com.circularchain.entity.PriceKind;
import com.circularchain.entity.Role;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class AdminDtos {

    private AdminDtos() {
    }

    public record ActivityItem(String type, String message, Instant at) {
    }

    public record AdminDashboardResponse(
            long totalCollectors,
            long totalRecyclers,
            long pendingVerifications,
            long activeLots,
            long completedTransactions,
            BigDecimal totalRecordedValue,
            BigDecimal totalCollectorEarnings,
            long totalPriceRecords,
            long sourcedPriceRecords,
            long pendingConfirmations,
            long openDisputes,
            List<ActivityItem> recentActivity
    ) {
    }

    public record AdminRecyclerResponse(
            Long id,
            String name,
            String phone,
            String authorizationNo,
            String contactPerson,
            String city,
            String state,
            boolean authorized,
            boolean active,
            BigDecimal reliability,
            BigDecimal minQuantityKg,
            List<String> materialCodes,
            Instant createdAt,
            Instant verifiedAt
    ) {
    }

    public record UpdateRecyclerRequest(
            Boolean authorized,
            Boolean active,
            @DecimalMin("0") BigDecimal reliability,
            @DecimalMin("0") BigDecimal minQuantityKg,
            Set<String> materialCodes
    ) {
    }

    public record AdminUserResponse(
            Long accountId,
            Long profileId,
            String phone,
            Role role,
            String name,
            boolean active,
            String city,
            String approvalStatus,
            Instant createdAt
    ) {
    }

    public record AdminTransactionResponse(
            Long handoverId,
            Long lotId,
            String collectorName,
            String recyclerName,
            BigDecimal actualWeightKg,
            BigDecimal finalPricePerKg,
            BigDecimal totalAmount,
            String paymentMode,
            String status,
            Instant submittedAt,
            Instant collectorConfirmedAt,
            Instant confirmedAt
    ) {
    }

    /** A handover the collector rejected, waiting for an administrator to look at it. */
    public record DisputeResponse(
            Long handoverId,
            Long lotId,
            String collectorName,
            String recyclerName,
            BigDecimal actualWeightKg,
            BigDecimal finalPricePerKg,
            BigDecimal totalAmount,
            BigDecimal priceDeviationPercent,
            Instant submittedAt,
            Instant rejectedAt,
            String reason
    ) {
    }

    public record CreateMaterialRequest(
            @NotBlank(message = "Code is required")
            @Pattern(regexp = "^[A-Z0-9_]{2,40}$", message = "Use capital letters, numbers or underscore")
            String code,
            @NotBlank(message = "Name is required") @Size(max = 80) String name,
            @Size(max = 500) String description,
            @Size(max = 40) String icon,
            boolean hazardous,
            @Size(max = 1000) String safetyNote,
            Boolean active
    ) {
    }

    public record UpdateMaterialRequest(
            @Size(max = 80)
            @Pattern(regexp = ".*\\S.*", message = "Name is required") String name,
            @Size(max = 500) String description,
            @Size(max = 40) String icon,
            Boolean hazardous,
            @Size(max = 1000) String safetyNote,
            Boolean active
    ) {
    }

    public record AdminPriceResponse(
            Long id,
            Long materialId,
            String materialCode,
            String materialName,
            BigDecimal pricePerKg,
            String location,
            String kind,
            String source,
            LocalDate sourceDate,
            Instant createdAt
    ) {
    }

    public record CreatePriceRequest(
            @NotNull(message = "Material is required") Long materialId,
            @NotNull(message = "Price is required")
            @DecimalMin(value = "0.01", message = "Price must be greater than zero")
            BigDecimal pricePerKg,
            @NotBlank(message = "Location is required") @Size(max = 160) String location,
            @NotNull(message = "Kind is required") PriceKind kind,
            @NotBlank(message = "Source is required") @Size(max = 200) String source,
            @NotNull(message = "Source date is required") LocalDate sourceDate
    ) {
    }

    public record AdminLotResponse(
            Long id,
            Long collectorId,
            String collectorName,
            String materialNames,
            BigDecimal estimatedWeightKg,
            String status,
            String city,
            String recyclerName,
            Instant createdAt
    ) {
    }

    public record AdminPriceListResponse(
            List<AdminPriceResponse> records,
            long sourcedCount,
            long simulatedCount
    ) {
    }

    public record LedgerAdjustmentRequest(
            @NotNull(message = "Lot is required") Long lotId,
            @NotNull(message = "Amount is required")
            @DecimalMin(value = "-999999999999.99", message = "Amount is too large")
            @DecimalMax(value = "999999999999.99", message = "Amount is too large")
            BigDecimal amount,
            @NotBlank(message = "A reason is required") @Size(max = 200) String reason,
            @NotNull(message = "An adjustment request id is required") UUID requestId
    ) {
    }

    public record AdminLotContextResponse(
            AdminLotResponse lot,
            List<LedgerDtos.LedgerEntryResponse> ledgerEntries
    ) {
    }

    public record AuditEventResponse(
            Long id,
            String actorPhone,
            String actorRole,
            String action,
            String entityType,
            String entityId,
            String requestId,
            String metadata,
            Instant createdAt
    ) {
    }
}
