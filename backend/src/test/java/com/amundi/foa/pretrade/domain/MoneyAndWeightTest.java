package com.amundi.foa.pretrade.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.model.Weight;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class MoneyAndWeightTest {

    @Test
    void money_keeps_two_decimals_with_bankers_rounding() {
        assertThat(Money.eur("10.125").amount()).isEqualByComparingTo("10.12");
        assertThat(Money.millions("5").amount()).isEqualByComparingTo("5000000");
        assertThat(Money.eur("1").plus(Money.eur("2.5")).minus(Money.eur("0.5"))).isEqualTo(Money.eur("3"));
    }

    @Test
    void weight_is_a_fraction_of_total_and_prints_as_percent() {
        Weight weight = Weight.of(Money.millions("8"), Money.millions("100"));

        assertThat(weight.fraction()).isEqualByComparingTo("0.08");
        assertThat(weight.percent()).isEqualByComparingTo(new BigDecimal("8.00"));
        assertThat(weight.toString()).isEqualTo("8.00%");
        assertThat(Weight.ofPercent("10").isGreaterThan(weight)).isTrue();
    }

    @Test
    void weight_of_an_empty_total_is_zero() {
        assertThat(Weight.of(Money.eur("1"), Money.ZERO)).isEqualTo(Weight.ZERO);
    }
}
