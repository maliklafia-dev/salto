package com.amundi.foa.pretrade.domain.model;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

public record Benchmark(BenchmarkId id, String name, Map<InstrumentId, Weight> weights) {

    private static final BigDecimal TOLERANCE = new BigDecimal("0.0001");

    public Benchmark {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(weights, "weights");
        BigDecimal total = weights.values().stream().map(Weight::fraction).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total.subtract(BigDecimal.ONE).abs().compareTo(TOLERANCE) > 0) {
            throw new IllegalArgumentException("Benchmark " + name + " weights must sum to 100%, got " + new Weight(total));
        }
        weights = Collections.unmodifiableMap(new LinkedHashMap<>(weights));
    }

    public Weight weightOf(InstrumentId instrumentId) {
        return weights.getOrDefault(instrumentId, Weight.ZERO);
    }
}
