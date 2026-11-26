package com.amundi.foa.pretrade.domain.market;

import java.time.Instant;
import java.util.Objects;

public record Sourced<T>(T value, String provider, Freshness freshness, Instant asOf) {

    public Sourced {
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(provider, "provider");
        Objects.requireNonNull(freshness, "freshness");
    }
}
