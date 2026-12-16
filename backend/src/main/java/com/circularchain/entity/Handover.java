package com.circularchain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Record of a physical handover.
 *
 * <p>Created by the recycler with the final weight and price. The lot is not
 * complete at that point: the collector must confirm the same numbers. Only
 * then does the status become COMPLETED and the ledger earning exist.</p>
 */
@Entity
@Table(name = "handover")
@Getter
@Setter
@NoArgsConstructor
public class Handover {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lot_id", nullable = false, unique = true)
    private Lot lot;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recycler_id", nullable = false)
    private Recycler recycler;

    @Column(name = "actual_weight_kg", nullable = false, precision = 10, scale = 2)
    private BigDecimal actualWeightKg;

    @Column(name = "final_price_per_kg", nullable = false, precision = 12, scale = 2)
    private BigDecimal finalPricePerKg;

    @Column(name = "total_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_mode", nullable = false, length = 20)
    private PaymentMode paymentMode;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private HandoverStatus status = HandoverStatus.PENDING_CONFIRMATION;

    /** Phone of the recycler who submitted the final numbers. */
    @Column(name = "confirmed_by", nullable = false, length = 15)
    private String confirmedBy;

    @Column(name = "confirmed_at", nullable = false)
    private Instant confirmedAt;

    @Column(name = "submitted_by", length = 15)
    private String submittedBy;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Column(name = "collector_confirmed_by", length = 15)
    private String collectorConfirmedBy;

    @Column(name = "collector_confirmed_at")
    private Instant collectorConfirmedAt;

    @Column(name = "collector_rejected_at")
    private Instant collectorRejectedAt;

    @Column(name = "collector_reject_reason", length = 300)
    private String collectorRejectReason;

    /** Signed deviation from the reference price at submission time. */
    @Column(name = "price_deviation_percent", precision = 8, scale = 2)
    private BigDecimal priceDeviationPercent;

    @Column(name = "note", length = 300)
    private String note;

    /** True for handovers completed under the old single-sided flow. */
    @Column(name = "legacy", nullable = false)
    private boolean legacy = false;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (confirmedAt == null) {
            confirmedAt = now;
        }
        if (submittedAt == null) {
            submittedAt = now;
        }
        if (submittedBy == null) {
            submittedBy = confirmedBy;
        }
    }
}
