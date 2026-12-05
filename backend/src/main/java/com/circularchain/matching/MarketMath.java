package com.circularchain.matching;

import java.math.BigDecimal;

public final class MarketMath {

    private MarketMath() {
    }

    /** Clamps any fraction into [0, 1]. */
    public static BigDecimal clampFraction(BigDecimal value) {
        return Money.clamp(value, BigDecimal.ZERO, BigDecimal.ONE);
    }
}
