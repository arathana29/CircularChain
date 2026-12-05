package com.circularchain.matching;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * A lot as the ranking algorithm sees it: no database, no Spring.
 * A lot contains one or more lines, each with a material id and weight.
 */
public final class Lot {

    public record Line(long materialId, BigDecimal weightKg) {
        public Line {
            Objects.requireNonNull(weightKg, "weightKg");
            if (weightKg.signum() <= 0) {
                throw new IllegalArgumentException("line weight must be positive");
            }
        }
    }

    private final long id;
    private final List<Line> lines;
    private final BigDecimal latitude;
    private final BigDecimal longitude;

    public Lot(long id, List<Line> lines, BigDecimal latitude, BigDecimal longitude) {
        if (lines == null || lines.isEmpty()) {
            throw new IllegalArgumentException("a lot needs at least one material line");
        }
        this.id = id;
        this.lines = List.copyOf(lines);
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public long id() {
        return id;
    }

    public List<Line> lines() {
        return lines;
    }

    public BigDecimal latitude() {
        return latitude;
    }

    public BigDecimal longitude() {
        return longitude;
    }

    public BigDecimal totalWeightKg() {
        return lines.stream().map(Line::weightKg).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public Set<Long> materialIds() {
        return lines.stream().map(Line::materialId).collect(Collectors.toSet());
    }

    public boolean hasLocation() {
        return latitude != null && longitude != null;
    }

    /** Weight of one material inside the lot (0 when absent). */
    public BigDecimal weightOf(long materialId) {
        return lines.stream()
                .filter(line -> line.materialId() == materialId)
                .map(Line::weightKg)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
