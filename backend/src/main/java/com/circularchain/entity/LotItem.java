package com.circularchain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "lot_item")
@Getter
@Setter
@NoArgsConstructor
public class LotItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lot_id", nullable = false)
    private Lot lot;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "material_id", nullable = false)
    private Material material;

    @Column(name = "estimated_weight_kg", nullable = false, precision = 10, scale = 2)
    private BigDecimal estimatedWeightKg;

    @Column(name = "photo_path", length = 300)
    private String photoPath;

    /** AI suggestion kept separate from the collector-confirmed material. */
    @Column(name = "predicted_label", length = 40)
    private String predictedLabel;

    @Column(name = "predicted_confidence", precision = 5, scale = 4)
    private BigDecimal predictedConfidence;
}
