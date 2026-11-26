package com.amundi.foa.pretrade.application.port.in;

import com.amundi.foa.pretrade.domain.market.FundamentalMetric;
import com.amundi.foa.pretrade.domain.market.Freshness;
import com.amundi.foa.pretrade.domain.market.NewsItem;
import com.amundi.foa.pretrade.domain.technical.TechnicalIndicators;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * News, fundamentals and technical indicators of one instrument, or of the largest holdings of a fund when no
 * instrument is given.
 */
public interface MarketInsightQuery {

    int NEWS_HOLDINGS = 5;
    int ANALYSED_HOLDINGS = 10;

    List<InstrumentNews> news(String portfolioId, String instrumentId, int days);

    List<FundamentalLine> fundamentals(String portfolioId, String instrumentId);

    List<TechnicalLine> technicals(String portfolioId, String instrumentId);

    record InstrumentNews(String instrumentId, String name, String provider, Freshness freshness, Instant asOf,
                          List<NewsItem> items) {
    }

    /**
     * Fundamentals with the median of sector peers. The median only uses peers of the same kind of data as the
     * instrument (live peers for live data, demo peers for demo data); {@code sectorMedianBasis} says which.
     */
    record FundamentalLine(String instrumentId, String name, String sector, String provider, Freshness freshness, Instant asOf,
                           Map<FundamentalMetric, BigDecimal> metrics, Map<FundamentalMetric, BigDecimal> sectorMedian,
                           int sectorPeers, String sectorMedianBasis, List<FundamentalSource> peerSources) {

        public FundamentalLine {
            peerSources = List.copyOf(peerSources);
        }

        public FundamentalLine(String instrumentId, String name, String sector, String provider, Freshness freshness, Instant asOf,
                               Map<FundamentalMetric, BigDecimal> metrics, Map<FundamentalMetric, BigDecimal> sectorMedian,
                               int sectorPeers, String sectorMedianBasis) {
            this(instrumentId, name, sector, provider, freshness, asOf, metrics, sectorMedian, sectorPeers,
                    sectorMedianBasis, List.of());
        }

        public FundamentalLine(String instrumentId, String name, String sector, String provider, Freshness freshness, Instant asOf,
                               Map<FundamentalMetric, BigDecimal> metrics, Map<FundamentalMetric, BigDecimal> sectorMedian,
                               int sectorPeers) {
            this(instrumentId, name, sector, provider, freshness, asOf, metrics, sectorMedian, sectorPeers,
                    freshness == Freshness.DEMO ? "DEMO_PEERS" : "LIVE_PEERS");
        }
    }

    record FundamentalSource(String instrumentId, String provider, Freshness freshness, Instant asOf) {
    }

    record TechnicalLine(String instrumentId, String name, String provider, Freshness freshness, Instant asOf,
                         TechnicalIndicators indicators) {
    }
}
