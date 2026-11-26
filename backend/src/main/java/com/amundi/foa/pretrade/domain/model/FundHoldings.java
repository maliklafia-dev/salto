package com.amundi.foa.pretrade.domain.model;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Composition of a fund, each constituent weight being a fraction of the fund net assets.
 */
public record FundHoldings(InstrumentId fundId, Map<InstrumentId, Weight> constituents) {

    private static final BigDecimal TOLERANCE = new BigDecimal("0.0001");

    public FundHoldings {
        Objects.requireNonNull(fundId, "fundId");
        Objects.requireNonNull(constituents, "constituents");
        BigDecimal total = constituents.values().stream()
                .map(Weight::fraction)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total.subtract(BigDecimal.ONE).abs().compareTo(TOLERANCE) > 0) {
            throw new IllegalArgumentException("Constituents of " + fundId + " must sum to 100%, got " + new Weight(total));
        }
        constituents = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(constituents));
    }
}
