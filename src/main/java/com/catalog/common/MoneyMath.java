package com.catalog.common;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class MoneyMath {

    private static final int SCALE = 2;

    private MoneyMath() {
    }

    public static BigDecimal money(BigDecimal value) {
        if (value == null) {
            return BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP);
        }
        return value.setScale(SCALE, RoundingMode.HALF_UP);
    }

    public static BigDecimal lineHtFromTtc(BigDecimal unitTtc, BigDecimal vatPercentage) {
        BigDecimal divisor = BigDecimal.ONE.add(vatPercentage.divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP));
        return money(unitTtc.divide(divisor, SCALE, RoundingMode.HALF_UP));
    }

    public static BigDecimal lineVat(BigDecimal lineHt, BigDecimal vatPercentage) {
        return money(lineHt.multiply(vatPercentage).divide(BigDecimal.valueOf(100), SCALE, RoundingMode.HALF_UP));
    }

    public static BigDecimal lineTtc(BigDecimal lineHt, BigDecimal lineVat) {
        return money(lineHt.add(lineVat));
    }
}
