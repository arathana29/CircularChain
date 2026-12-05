package com.circularchain.matching;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;

/**
 * A recycler as the ranking algorithm sees it. Prices are per material id and
 * per kilogram. Reliability is already normalised to 0..1.
 */
public final class Recycler {

    private final long id;
    private final String name;
    private final BigDecimal latitude;
    private final BigDecimal longitude;
    private final boolean active;
    private final boolean authorized;
    private final BigDecimal reliability;
    private final BigDecimal minQuantityKg;
    private final Set<Long> acceptedMaterialIds;
    private final Map<Long, BigDecimal> pricesPerKg;

    public Recycler(long id,
                    String name,
                    BigDecimal latitude,
                    BigDecimal longitude,
                    boolean active,
                    boolean authorized,
                    BigDecimal reliability,
                    BigDecimal minQuantityKg,
                    Set<Long> acceptedMaterialIds,
                    Map<Long, BigDecimal> pricesPerKg) {
        this.id = id;
        this.name = name;
        this.latitude = latitude;
        this.longitude = longitude;
        this.active = active;
        this.authorized = authorized;
        this.reliability = reliability;
        this.minQuantityKg = minQuantityKg;
        this.acceptedMaterialIds = acceptedMaterialIds == null ? Set.of() : Set.copyOf(acceptedMaterialIds);
        this.pricesPerKg = pricesPerKg == null ? Map.of() : Map.copyOf(pricesPerKg);
    }

    public long id() {
        return id;
    }

    public String name() {
        return name;
    }

    public BigDecimal latitude() {
        return latitude;
    }

    public BigDecimal longitude() {
        return longitude;
    }

    public boolean active() {
        return active;
    }

    public boolean authorized() {
        return authorized;
    }

    public BigDecimal reliability() {
        return reliability;
    }

    public BigDecimal minQuantityKg() {
        return minQuantityKg;
    }

    public Set<Long> acceptedMaterialIds() {
        return acceptedMaterialIds;
    }

    public BigDecimal priceFor(long materialId) {
        return pricesPerKg.get(materialId);
    }

    public Map<Long, BigDecimal> pricesPerKg() {
        return pricesPerKg;
    }
}
