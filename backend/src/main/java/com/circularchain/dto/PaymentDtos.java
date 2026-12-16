package com.circularchain.dto;

import com.circularchain.entity.PaymentMode;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;

public final class PaymentDtos {

    private PaymentDtos() {
    }

    /**
     * A payment record is a statement by the recycler. It never proves that
     * money reached the collector: the collector confirms receipt separately,
     * and even that confirmation is only a statement.
     *
     * <p>Partial payments are not supported yet, so when {@code amount} is sent
     * it must equal the agreed handover total.</p>
     */
    public record RecordPaymentRequest(
            @NotNull(message = "Payment mode is required") PaymentMode mode,

            @NotNull(message = "Payment status is required")
            com.circularchain.entity.PaymentStatus status,

            @Size(max = 120) String reference,

            @DecimalMin(value = "0.01", message = "Amount must be greater than zero")
            BigDecimal amount,

            @Size(max = 300) String note
    ) {
    }

    /**
     * @param receiptConfirmed true when the collector confirmed the record; it
     *                         still does not prove a bank transfer
     */
    public record PaymentView(
            Long id,
            Long handoverId,
            String mode,
            String status,
            String reference,
            BigDecimal amount,
            String note,
            Instant paidAt,
            Instant collectorConfirmedAt,
            Instant createdAt,
            boolean receiptConfirmed
    ) {
    }
}
