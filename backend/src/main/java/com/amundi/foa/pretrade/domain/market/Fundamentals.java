package com.amundi.foa.pretrade.domain.market;

import com.amundi.foa.pretrade.domain.model.InstrumentId;
import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public record Fundamentals(InstrumentId instrument, Map<FundamentalMetric, BigDecimal> metrics, Provenance provenance) {

    public Fundamentals {
        Objects.requireNonNull(instrument, "instrument");
        Objects.requireNonNull(provenance, "provenance");
        Map<FundamentalMetric, BigDecimal> copy = new EnumMap<>(FundamentalMetric.class);
        metrics.forEach((metric, value) -> {
            if (value != null) {
                copy.put(metric, value);
            }
        });
        metrics = Map.copyOf(copy);
    }

    public Optional<BigDecimal> metric(FundamentalMetric metric) {
        return Optional.ofNullable(metrics.get(metric));
    }
}
