package com.circularchain.matching;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Distance helpers. Distances are straight-line (Haversine) estimates and are
 * multiplied by a road factor, because real roads are not straight.
 * They are deliberately NOT described as exact road distances.
 */
public final class Geo {

    private static final double EARTH_RADIUS_KM = 6371.0088;

    private Geo() {
    }

    /** Great-circle distance in kilometres. */
    public static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS_KM * c;
    }

    /** Straight-line distance multiplied by the road factor. */
    public static double roadKm(double lat1, double lon1, double lat2, double lon2, double roadFactor) {
        return haversineKm(lat1, lon1, lat2, lon2) * roadFactor;
    }

    /** Rounded to 0.1 km for display. */
    public static BigDecimal roundKm(double km) {
        return BigDecimal.valueOf(km).setScale(1, RoundingMode.HALF_UP);
    }
}
