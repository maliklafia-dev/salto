package com.amundi.foa.pretrade.application.port.in;

import com.amundi.foa.pretrade.domain.market.Freshness;
import com.amundi.foa.pretrade.domain.risk.RiskMetrics;
import java.time.Instant;
import java.util.List;

/**
 * Risk of a fund before and after proposed orders. Metrics are absent when the status is INSUFFICIENT_DATA.
 */
public record RiskLensReport(String portfolioId, Status status, int observations, RiskMetrics before, RiskMetrics after,
                             List<SeriesSource> sources, List<CorrelationPair> correlations) {

    public static final int MIN_OBSERVATIONS = 60;
    public static final int REQUESTED_DAYS = 261;

    public enum Status {
        OK,
        INSUFFICIENT_DATA
    }

    public RiskLensReport {
        sources = List.copyOf(sources);
        correlations = List.copyOf(correlations);
    }

    /**
     * LIVE when every series is live (possibly stale), DEMO when every series is demo, MIXED otherwise: mixed
     * figures combine real and synthetic prices and must be read as indicative only.
     */
    public String getDataQuality() {
        boolean anyDemo = sources.stream().anyMatch(source -> source.freshness() == Freshness.DEMO);
        boolean anyLive = sources.stream().anyMatch(source -> source.freshness() != Freshness.DEMO);
        if (anyDemo && anyLive) {
            return "MIXED";
        }
        return anyDemo ? "DEMO" : "LIVE";
    }

    public record SeriesSource(String instrumentId, String provider, Freshness freshness, Instant asOf, int closes) {
    }

    public record CorrelationPair(String left, String right, double correlation) {
    }
}
