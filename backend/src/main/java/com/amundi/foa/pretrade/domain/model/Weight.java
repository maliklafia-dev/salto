package com.amundi.foa.pretrade.domain.model;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Portfolio weight stored as a fraction of total assets (0.05 means 5%). Active weights may be negative.
 */
public record Weight(BigDecimal fraction) implements Comparable<Weight> {

    public static final Weight ZERO = new Weight(BigDecimal.ZERO);
    private static final int SCALE = 10;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    public Weight {
        Objects.requireNonNull(fraction, "fraction");
        fraction = fraction.setScale(SCALE, RoundingMode.HALF_EVEN);
    }

    public static Weight ofPercent(String percent) {
        return ofPercent(new BigDecimal(percent));
    }

    public static Weight ofPercent(BigDecimal percent) {
        return new Weight(percent.divide(HUNDRED, MathContext.DECIMAL64));
    }

    public static Weight of(Money part, Money total) {
        if (total.isZero()) {
            return ZERO;
        }
        return new Weight(part.amount().divide(total.amount(), MathContext.DECIMAL64));
    }

    public Weight plus(Weight other) {
        return new Weight(fraction.add(other.fraction));
    }

    public Weight minus(Weight other) {
        return new Weight(fraction.subtract(other.fraction));
    }

    public Weight times(Weight other) {
        return new Weight(fraction.multiply(other.fraction));
    }

    public Weight abs() {
        return new Weight(fraction.abs());
    }

    public BigDecimal percent() {
        return fraction.multiply(HUNDRED).setScale(2, RoundingMode.HALF_EVEN);
    }

    public boolean isZero() {
        return fraction.signum() == 0;
    }

    public boolean isPositive() {
        return fraction.signum() > 0;
    }

    public boolean isGreaterThan(Weight other) {
        return compareTo(other) > 0;
    }

    @Override
    public int compareTo(Weight other) {
        return fraction.compareTo(other.fraction);
    }

    @Override
    public String toString() {
        return percent().toPlainString() + "%";
    }
}
