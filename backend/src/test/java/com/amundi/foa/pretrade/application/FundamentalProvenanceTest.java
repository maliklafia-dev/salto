package com.amundi.foa.pretrade.application;

import com.amundi.foa.pretrade.application.market.ProviderStatus;
import com.amundi.foa.pretrade.application.port.in.MarketDataQuery;
import com.amundi.foa.pretrade.application.service.MarketInsightService;
import com.amundi.foa.pretrade.domain.market.Freshness;
import com.amundi.foa.pretrade.domain.market.FundamentalMetric;
import com.amundi.foa.pretrade.domain.market.Fundamentals;
import com.amundi.foa.pretrade.domain.market.NewsItem;
import com.amundi.foa.pretrade.domain.market.PriceHistory;
import com.amundi.foa.pretrade.domain.market.Provenance;
import com.amundi.foa.pretrade.domain.market.Quote;
import com.amundi.foa.pretrade.domain.market.Sourced;
import com.amundi.foa.pretrade.domain.model.AssetType;
import com.amundi.foa.pretrade.domain.model.Instrument;
import com.amundi.foa.pretrade.domain.model.InstrumentId;
import com.amundi.foa.pretrade.domain.model.Sector;
import com.amundi.foa.pretrade.infrastructure.DemoWiring;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FundamentalProvenanceTest {

    private static final Instant NOW = Instant.parse("2026-11-02T10:00:00Z");

    @Test
    void every_comparable_sector_peer_retains_its_source_freshness_and_timestamp() {
        DemoWiring wiring = new DemoWiring();
        InstrumentId issuer = InstrumentId.of("ASML.AS");
        InstrumentId stalePeer = wiring.marketData.all().stream()
                .filter(instrument -> instrument.type() == AssetType.EQUITY
                        && instrument.sector() == Sector.INFORMATION_TECHNOLOGY && !instrument.id().equals(issuer))
                .map(Instrument::id).findFirst().orElseThrow();
        MarketDataQuery market = new FundamentalFixture(issuer, stalePeer);
        MarketInsightService insights = new MarketInsightService(wiring.marketData, wiring.marketData, market);

        var line = insights.fundamentals("AMUNDI-EUR-ISR", issuer.value()).get(0);
        JsonNode result = new ObjectMapper().findAndRegisterModules()
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS).valueToTree(line);

        assertThat(line.sectorPeers()).isEqualTo(2);
        assertThat(line.sectorMedian().get(FundamentalMetric.PRICE_EARNINGS)).isEqualByComparingTo("20");
        assertThat(result.path("peerSources")).hasSize(2);
        JsonNode stale = findSource(result.path("peerSources"), stalePeer.value());
        assertThat(stale.path("provider").asText()).isEqualTo("peer-feed");
        assertThat(stale.path("freshness").asText()).isEqualTo("STALE");
        assertThat(stale.path("asOf").asText()).isEqualTo("2026-10-20T10:00:00Z");
        JsonNode current = findSource(result.path("peerSources"), issuer.value());
        assertThat(current.path("provider").asText()).isEqualTo("issuer-feed");
        assertThat(current.path("freshness").asText()).isEqualTo("LIVE");
        assertThat(current.path("asOf").asText()).isEqualTo(NOW.toString());
        for (JsonNode source : result.path("peerSources")) {
            assertThat(source.path("freshness").asText()).isNotEqualTo("DEMO");
        }
    }

    private static JsonNode findSource(JsonNode sources, String instrumentId) {
        for (JsonNode source : sources) {
            if (instrumentId.equals(source.path("instrumentId").asText())) {
                return source;
            }
        }
        throw new AssertionError("Missing comparable peer source: " + instrumentId);
    }

    private record FundamentalFixture(InstrumentId issuer, InstrumentId stalePeer) implements MarketDataQuery {
        @Override
        public Sourced<Fundamentals> fundamentals(InstrumentId instrument) {
            boolean selectedIssuer = instrument.equals(issuer);
            boolean selectedPeer = instrument.equals(stalePeer);
            Freshness freshness = selectedIssuer ? Freshness.LIVE : selectedPeer ? Freshness.STALE : Freshness.DEMO;
            String provider = selectedIssuer ? "issuer-feed" : selectedPeer ? "peer-feed" : "demo";
            Instant asOf = selectedPeer ? Instant.parse("2026-10-20T10:00:00Z") : NOW;
            BigDecimal pe = new BigDecimal(selectedIssuer ? "10" : selectedPeer ? "30" : "100");
            Fundamentals value = new Fundamentals(instrument, Map.of(FundamentalMetric.PRICE_EARNINGS, pe),
                    new Provenance(provider, freshness != Freshness.DEMO, asOf));
            return new Sourced<>(value, provider, freshness, asOf);
        }

        @Override public Sourced<Quote> quote(InstrumentId instrument) { throw new UnsupportedOperationException(); }
        @Override public Sourced<PriceHistory> dailyCloses(InstrumentId instrument, int days) { throw new UnsupportedOperationException(); }
        @Override public Sourced<List<NewsItem>> news(InstrumentId instrument, int days) { throw new UnsupportedOperationException(); }
        @Override public List<ProviderStatus> providers() { return List.of(); }
    }
}
