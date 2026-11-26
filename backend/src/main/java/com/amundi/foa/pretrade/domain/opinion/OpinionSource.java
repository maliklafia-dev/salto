package com.amundi.foa.pretrade.domain.opinion;

import com.amundi.foa.pretrade.domain.market.Freshness;
import java.time.Instant;
import java.util.Objects;

public record OpinionSource(String instrumentId, String provider, Freshness freshness, Instant asOf) {
    public OpinionSource {
        Objects.requireNonNull(instrumentId, "instrumentId");
        Objects.requireNonNull(provider, "provider");
        Objects.requireNonNull(freshness, "freshness");
        Objects.requireNonNull(asOf, "asOf");
    }
}
