package com.circularchain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * One immutable prediction for one lot item.
 *
 * <p>A CLIENT_SUGGESTION comes from the phone and is never authoritative. A
 * SERVER_MODEL row may only be written by the server-side inference boundary.
 * Neither kind can overwrite the collector-confirmed material.</p>
 */
@Entity
@Table(name = "ai_prediction")
@Getter
@Setter
@NoArgsConstructor
public class AiPrediction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "lot_item_id", nullable = false)
    private Long lotItemId;

    @Column(name = "label", length = 40)
    private String label;

    @Column(name = "confidence", precision = 5, scale = 4)
    private BigDecimal confidence;

    @Column(name = "model_name", nullable = false, length = 80)
    private String modelName;

    @Column(name = "model_version", length = 40)
    private String modelVersion;

    @Column(name = "inference_id", length = 80)
    private String inferenceId;

    @Column(name = "source", nullable = false, length = 30)
    private String source;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private PredictionStatus status = PredictionStatus.SUGGESTED;

    @Column(name = "reviewed_by", length = 15)
    private String reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}
