package com.amundi.foa.pretrade.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.application.market.MarketDataService;
import com.amundi.foa.pretrade.application.market.StalenessPolicy;
import com.amundi.foa.pretrade.application.port.in.MarketInsightQuery.FundamentalLine;
import com.amundi.foa.pretrade.application.port.in.MarketInsightQuery.InstrumentNews;
import com.amundi.foa.pretrade.application.port.in.MarketInsightQuery.TechnicalLine;
import com.amundi.foa.pretrade.application.service.MarketInsightService;
import com.amundi.foa.pretrade.domain.market.DataKind;
import com.amundi.foa.pretrade.domain.market.Freshness;
import com.amundi.foa.pretrade.domain.market.FundamentalMetric;
import com.amundi.foa.pretrade.domain.market.MarketDataProvider;
import com.amundi.foa.pretrade.domain.model.AssetType;
import com.amundi.foa.pretrade.domain.model.Instrument;
import com.amundi.foa.pretrade.domain.model.Sector;
import com.amundi.foa.pretrade.infrastructure.DemoWiring;
import com.amundi.foa.pretrade.infrastructure.marketdata.providers.DemoMarketDataProvider;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MarketInsightServiceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-02T10:00:00Z"), ZoneOffset.UTC);
    private final DemoWiring wiring = new DemoWiring();
    private final MarketDataService market;
    private final MarketInsightService insights;

    MarketInsightServiceTest() {
        Map<DataKind, List<MarketDataProvider>> chains = new EnumMap<>(DataKind.class);
        Map<DataKind, Duration> ttl = new EnumMap<>(DataKind.class);
        for (DataKind kind : DataKind.values()) {
            chains.put(kind, List.of(new DemoMarketDataProvider(CLOCK)));
            ttl.put(kind, Duration.ofMinutes(5));
        }
        market = new MarketDataService(wiring.marketData, chains, Map.of(), ttl, StalenessPolicy.defaults(), CLOCK);
        insights = new MarketInsightService(wiring.marketData, wiring.marketData, market);
    }

    @Test
    void news_cover_the_five_largest_holdings_with_provider_and_freshness() {
        List<InstrumentNews> news = insights.news("AMUNDI-EUR-ISR", null, 7);

        assertThat(news).hasSize(5).allSatisfy(item -> {
            assertThat(item.provider()).isEqualTo("demo");
            assertThat(item.freshness()).isEqualTo(Freshness.DEMO);
        });
    }

    @Test
    void the_sector_median_is_the_median_of_the_peers_that_report_the_metric() {
        FundamentalLine asml = insights.fundamentals("AMUNDI-EUR-ISR", "ASML.AS").get(0);
        List<Instrument> peers = wiring.marketData.all().stream()
                .filter(instrument -> instrument.type() == AssetType.EQUITY && instrument.sector() == Sector.INFORMATION_TECHNOLOGY)
                .toList();
        List<BigDecimal> values = peers.stream()
                .map(peer -> market.fundamentals(peer.id()).value().metric(FundamentalMetric.PRICE_EARNINGS).orElseThrow())
                .sorted().toList();
        int size = values.size();
        BigDecimal median = size % 2 == 1 ? values.get(size / 2)
                : values.get(size / 2 - 1).add(values.get(size / 2)).divide(BigDecimal.valueOf(2));

        assertThat(asml.sectorPeers()).isEqualTo(size);
        assertThat(asml.sectorMedian().get(FundamentalMetric.PRICE_EARNINGS)).isEqualByComparingTo(median);
        assertThat(asml.provider()).isEqualTo("demo");
    }

    @Test
    void technical_indicators_are_given_for_the_largest_holdings() {
        List<TechnicalLine> lines = insights.technicals("AMUNDI-EUR-ISR", null);

        assertThat(lines).hasSizeLessThanOrEqualTo(10).isNotEmpty();
        assertThat(lines).allSatisfy(line -> {
            assertThat(line.indicators().sma200()).isNotNull();
            assertThat(line.freshness()).isEqualTo(Freshness.DEMO);
        });
    }
}
