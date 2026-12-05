package com.circularchain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/**
 * A recycler accepts a material at a declared buying price.
 * Rows are the source of truth for both eligibility and ranking price.
 */
@Entity
@Table(name = "recycler_material")
@IdClass(RecyclerMaterialKey.class)
@Getter
@Setter
@NoArgsConstructor
public class RecyclerMaterial {

    @Id
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recycler_id", nullable = false)
    private Recycler recycler;

    @Id
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "material_id", nullable = false)
    private Material material;

    @Column(name = "price_per_kg", precision = 12, scale = 2)
    private BigDecimal pricePerKg;

    public RecyclerMaterial(Recycler recycler, Material material, BigDecimal pricePerKg) {
        this.recycler = recycler;
        this.material = material;
        this.pricePerKg = pricePerKg;
    }
}
