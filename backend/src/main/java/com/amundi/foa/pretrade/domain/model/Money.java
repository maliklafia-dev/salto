package com.amundi.foa.pretrade.domain.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Amount in the portfolio base currency (EUR). Non-EUR instruments are priced in EUR in the demo dataset.
 */
public record Money(BigDecimal amount) implements Comparable<Money> {

    public static final String BASE_CURRENCY = "EUR";
    public static final Money ZERO = new Money(BigDecimal.ZERO);
    private static final int SCALE = 2;

    public Money {
        Objects.requireNonNull(amount, "amount");
        amount = amount.setScale(SCALE, RoundingMode.HALF_EVEN);
    }

    public static Money eur(String amount) {
        return new Money(new BigDecimal(amount));
    }

    public static Money eur(long amount) {
        return new Money(BigDecimal.valueOf(amount));
    }

    public static Money millions(String millions) {
        return new Money(new BigDecimal(millions).movePointRight(6));
    }

    public Money plus(Money other) {
        return new Money(amount.add(other.amount));
    }

    public Money minus(Money other) {
        return new Money(amount.subtract(other.amount));
    }

    public Money times(BigDecimal factor) {
        return new Money(amount.multiply(factor));
    }

    public boolean isPositive() {
        return amount.signum() > 0;
    }

    public boolean isNegative() {
        return amount.signum() < 0;
    }

    public boolean isZero() {
        return amount.signum() == 0;
    }

    public boolean isGreaterThan(Money other) {
        return compareTo(other) > 0;
    }

    @Override
    public int compareTo(Money other) {
        return amount.compareTo(other.amount);
    }

    @Override
    public String toString() {
        return amount.toPlainString() + " " + BASE_CURRENCY;
    }
}
