package com.amundi.foa.pretrade.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.application.market.MarketDataService;
import com.amundi.foa.pretrade.application.market.ProviderStatus;
import com.amundi.foa.pretrade.application.market.StalenessPolicy;
import com.amundi.foa.pretrade.application.port.in.MarketDataQuery;
import com.amundi.foa.pretrade.application.port.in.OrderRequest;
import com.amundi.foa.pretrade.application.port.in.RiskLensReport;
import com.amundi.foa.pretrade.application.service.InstrumentResolver;
import com.amundi.foa.pretrade.application.service.OrderRequestTranslator;
import com.amundi.foa.pretrade.application.service.RiskLensService;
import com.amundi.foa.pretrade.domain.market.DataKind;
import com.amundi.foa.pretrade.domain.market.Freshness;
import com.amundi.foa.pretrade.domain.market.Fundamentals;
import com.amundi.foa.pretrade.domain.market.MarketDataProvider;
import com.amundi.foa.pretrade.domain.market.NewsItem;
import com.amundi.foa.pretrade.domain.market.PriceHistory;
import com.amundi.foa.pretrade.domain.market.Quote;
import com.amundi.foa.pretrade.domain.market.Sourced;
import com.amundi.foa.pretrade.domain.model.InstrumentId;
import com.amundi.foa.pretrade.domain.risk.StressScenario;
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

class RiskLensServiceTest {

    private static final String ISR = "AMUNDI-EUR-ISR";
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-02T10:00:00Z"), ZoneOffset.UTC);

    private final DemoWiring wiring = new DemoWiring();

    private RiskLensService service(MarketDataQuery market) {
        return new RiskLensService(wiring.loader, new OrderRequestTranslator(new InstrumentResolver(wiring.marketData)),
                wiring.lookThrough, wiring.marketData, market);
    }

    private MarketDataQuery demoMarket() {
        Map<DataKind, List<MarketDataProvider>> chains = new EnumMap<>(DataKind.class);
        Map<DataKind, Duration> ttl = new EnumMap<>(DataKind.class);
        for (DataKind kind : DataKind.values()) {
            chains.put(kind, List.of(new DemoMarketDataProvider(CLOCK)));
            ttl.put(kind, Duration.ofMinutes(5));
        }
        return new MarketDataService(wiring.marketData, chains, Map.of(), ttl, StalenessPolicy.defaults(), CLOCK);
    }

    private static List<OrderRequest> swap() {
        BigDecimal amount = new BigDecimal("5000000");
        return List.of(new OrderRequest("SELL", "TotalEnergies", amount, null), new OrderRequest("BUY", "ASML", amount, null));
    }

    @Test
    void the_risk_lens_gives_metrics_before_and_after_the_orders_on_a_year_of_prices() {
        RiskLensReport report = service(demoMarket()).riskLens(ISR, swap());

        assertThat(report.status()).isEqualTo(RiskLensReport.Status.OK);
        assertThat(report.observations()).isEqualTo(260);
        assertThat(report.before().volatility()).isGreaterThan(0.0);
        assertThat(report.after().volatility()).isNotEqualTo(report.before().volatility());
        assertThat(report.after().historicalVar99()).isGreaterThanOrEqualTo(report.after().historicalVar95());
        assertThat(report.after().stressLosses()).containsKeys(StressScenario.values());
        assertThat(report.after().stressLosses().get(StressScenario.OIL_UP_30PCT))
                .isLessThan(report.before().stressLosses().get(StressScenario.OIL_UP_30PCT));
    }

    @Test
    void every_price_series_used_reports_its_provider_and_freshness() {
        RiskLensReport report = service(demoMarket()).riskLens(ISR, List.of());

        assertThat(report.sources()).isNotEmpty().allSatisfy(source -> {
            assertThat(source.provider()).isEqualTo("demo");
            assertThat(source.freshness()).isEqualTo(Freshness.DEMO);
        });
        assertThat(report.after()).isEqualTo(report.before());
        assertThat(report.correlations()).isNotEmpty().allSatisfy(pair -> assertThat(pair.correlation()).isBetween(-1.0, 1.0));
    }

    @Test
    void fewer_than_sixty_common_observations_give_an_explicit_insufficient_data_result() {
        MarketDataQuery shortHistory = new ShortHistoryMarket(demoMarket(), 30);

        RiskLensReport report = service(shortHistory).riskLens(ISR, swap());

        assertThat(report.status()).isEqualTo(RiskLensReport.Status.INSUFFICIENT_DATA);
        assertThat(report.observations()).isEqualTo(29);
        assertThat(report.before()).isNull();
        assertThat(report.after()).isNull();
    }

    private record ShortHistoryMarket(MarketDataQuery delegate, int closes) implements MarketDataQuery {
        @Override
        public Sourced<Quote> quote(InstrumentId instrument) {
            return delegate.quote(instrument);
        }

        @Override
        public Sourced<PriceHistory> dailyCloses(InstrumentId instrument, int days) {
            Sourced<PriceHistory> full = delegate.dailyCloses(instrument, days);
            return new Sourced<>(full.value().lastDays(closes), full.provider(), full.freshness(), full.asOf());
        }

        @Override
        public Sourced<List<NewsItem>> news(InstrumentId instrument, int days) {
            return delegate.news(instrument, days);
        }

        @Override
        public Sourced<Fundamentals> fundamentals(InstrumentId instrument) {
            return delegate.fundamentals(instrument);
        }

        @Override
        public List<ProviderStatus> providers() {
            return delegate.providers();
        }
    }
}
