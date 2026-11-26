package com.amundi.foa.pretrade.application.market;

import com.amundi.foa.pretrade.domain.market.DataKind;
import com.amundi.foa.pretrade.domain.market.Freshness;
import com.amundi.foa.pretrade.domain.market.Provenance;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;

public final class StalenessPolicy {

    private final Map<DataKind, Duration> thresholds;

    public StalenessPolicy(Map<DataKind, Duration> thresholds) {
        for (DataKind kind : DataKind.values()) {
            if (!thresholds.containsKey(kind)) {
                throw new IllegalArgumentException("Missing staleness threshold for " + kind);
            }
        }
        this.thresholds = new EnumMap<>(thresholds);
    }

    public static StalenessPolicy defaults() {
        Map<DataKind, Duration> thresholds = new EnumMap<>(DataKind.class);
        thresholds.put(DataKind.QUOTE, Duration.ofMinutes(15));
        thresholds.put(DataKind.DAILY_CLOSES, Duration.ofDays(3));
        thresholds.put(DataKind.NEWS, Duration.ofHours(24));
        thresholds.put(DataKind.FUNDAMENTALS, Duration.ofDays(7));
        return new StalenessPolicy(thresholds);
    }

    public Freshness freshness(DataKind kind, Provenance provenance, Instant now) {
        if (!provenance.live()) {
            return Freshness.DEMO;
        }
        return provenance.asOf().plus(thresholds.get(kind)).isBefore(now) ? Freshness.STALE : Freshness.LIVE;
    }
}
