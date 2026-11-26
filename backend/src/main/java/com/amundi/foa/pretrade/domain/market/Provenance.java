package com.amundi.foa.pretrade.domain.market;

import java.time.Instant;
import java.util.Objects;

public record Provenance(String provider, boolean live, Instant asOf) {

    public Provenance {
        Objects.requireNonNull(provider, "provider");
        Objects.requireNonNull(asOf, "asOf");
    }

    public static Provenance demo(Instant asOf) {
        return new Provenance("demo", false, asOf);
    }
}
