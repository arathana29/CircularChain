package com.circularchain.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "recycler")
@Getter
@Setter
@NoArgsConstructor
public class Recycler {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name", nullable = false, length = 160)
    private String name;

    @Column(name = "phone", nullable = false, unique = true, length = 15)
    private String phone;

    @Column(name = "authorization_no", nullable = false, unique = true, length = 80)
    private String authorizationNo;

    @Column(name = "contact_person", length = 120)
    private String contactPerson;

    @Column(name = "address", length = 300)
    private String address;

    @Column(name = "city", length = 120)
    private String city;

    @Column(name = "district", length = 120)
    private String district;

    @Column(name = "state", length = 120)
    private String state;

    @Column(name = "latitude", nullable = false, precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(name = "longitude", nullable = false, precision = 9, scale = 6)
    private BigDecimal longitude;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    /** Only an administrator can set this to true. */
    @Column(name = "authorized", nullable = false)
    private boolean authorized = false;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    /** Normalised reliability 0..1 used by the ranking algorithm. */
    @Column(name = "reliability", nullable = false, precision = 4, scale = 3)
    private BigDecimal reliability = new BigDecimal("0.700");

    @Column(name = "min_quantity_kg", nullable = false, precision = 10, scale = 2)
    private BigDecimal minQuantityKg = BigDecimal.ZERO;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "recycler", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private List<RecyclerMaterial> materials = new ArrayList<>();

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public boolean accepts(Long materialId) {
        return materials.stream().anyMatch(m -> m.getMaterial().getId().equals(materialId));
    }

    /** Buying price for a material, or null when not published. */
    public BigDecimal priceFor(Long materialId) {
        return materials.stream()
                .filter(m -> m.getMaterial().getId().equals(materialId))
                .map(RecyclerMaterial::getPricePerKg)
                .filter(java.util.Objects::nonNull)
                .findFirst()
                .orElse(null);
    }

    public List<Material> acceptedMaterials() {
        return materials.stream().map(RecyclerMaterial::getMaterial).toList();
    }
}
