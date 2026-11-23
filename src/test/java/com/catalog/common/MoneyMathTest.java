package com.catalog.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class MoneyMathTest {

    @Test
    void splitsTtcUsingVatPercentage() {
        BigDecimal ht = MoneyMath.lineHtFromTtc(new BigDecimal("3.49"), new BigDecimal("5.5"));
        BigDecimal vat = MoneyMath.lineVat(ht, new BigDecimal("5.5"));
        assertThat(ht).isEqualByComparingTo("3.31");
        assertThat(vat).isEqualByComparingTo("0.18");
        assertThat(MoneyMath.lineTtc(ht, vat)).isEqualByComparingTo("3.49");
    }

    @Test
    void moneyNullIsZeroScaleTwo() {
        assertThat(MoneyMath.money(null)).isEqualByComparingTo("0.00");
        assertThat(MoneyMath.money(new BigDecimal("1.234")).scale()).isEqualTo(2);
    }
}
