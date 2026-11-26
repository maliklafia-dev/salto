package com.amundi.foa.pretrade.application.market;

import static com.amundi.foa.pretrade.application.market.MarketTestKit.ASML;
import static com.amundi.foa.pretrade.application.market.MarketTestKit.TTE;
import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.application.market.MarketTestKit.FakeProvider;
import com.amundi.foa.pretrade.application.market.MarketTestKit.MutableClock;
import com.amundi.foa.pretrade.domain.market.DataKind;
import com.amundi.foa.pretrade.domain.market.MarketDataProvider;
import com.amundi.foa.pretrade.domain.market.MarketEvent.QuoteBoard;
import com.amundi.foa.pretrade.domain.market.ProviderException;
import com.amundi.foa.pretrade.domain.model.BenchmarkId;
import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.model.Portfolio;
import com.amundi.foa.pretrade.domain.model.PortfolioId;
import com.amundi.foa.pretrade.domain.model.Position;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class MarketDataResilienceTest {

    private final MutableClock clock = new MutableClock();
    private final FakeProvider live = new FakeProvider("yahoo", true);
    private final FakeProvider demo = new FakeProvider("demo", false);

    private MarketDataService service(Duration ttl) {
        Map<DataKind, List<MarketDataProvider>> chains = new EnumMap<>(DataKind.class);
        Map<DataKind, Duration> ttls = new EnumMap<>(DataKind.class);
        for (DataKind kind : DataKind.values()) {
            chains.put(kind, List.of(live, demo));
            ttls.put(kind, ttl);
        }
        return new MarketDataService(MarketTestKit.catalog(ASML, TTE), chains, Map.of(), ttls, StalenessPolicy.defaults(), clock);
    }

    @Test
    void a_provider_in_outage_is_left_aside_for_a_minute_then_tried_again() {
        live.failing(ProviderException.Reason.UNAVAILABLE);
        MarketDataService service = service(Duration.ZERO);

        service.quote(ASML.id());
        service.quote(TTE.id());
        assertThat(live.calls).isEqualTo(1);

        clock.advance(Duration.ofSeconds(61));
        service.quote(TTE.id());
        assertThat(live.calls).isEqualTo(2);
    }

    @Test
    void a_demo_fallback_is_cached_one_minute_at_most_so_live_data_comes_back() {
        live.empty();
        MarketDataService service = service(Duration.ofHours(12));
        assertThat(service.quote(ASML.id()).provider()).isEqualTo("demo");

        clock.advance(Duration.ofSeconds(61));
        service.quote(ASML.id());

        assertThat(live.calls).isEqualTo(2);
    }

    @Test
    void the_cache_stays_bounded_whatever_the_requested_days() {
        MarketDataService service = service(Duration.ofHours(1));

        for (int days = 1; days <= MarketDataService.MAX_DAYS; days++) {
            service.dailyCloses(ASML.id(), days);
            service.dailyCloses(TTE.id(), days);
        }

        assertThat(service.cachedEntries()).isLessThanOrEqualTo(MarketDataService.MAX_CACHE_ENTRIES);
    }

    @Test
    void no_change_is_reported_when_the_provider_differs_from_the_previous_refresh() {
        MarketDataService market = service(Duration.ZERO);
        Portfolio fund = new Portfolio(PortfolioId.of("FUND-A"), "Fund A", BenchmarkId.of("B"), Money.eur("1"),
                List.of(new Position(ASML.id(), Money.eur("10"))));
        QuoteBoardRefresher refresher = new QuoteBoardRefresher(id -> Optional.of(fund), MarketTestKit.catalog(ASML, TTE),
                market, event -> { }, clock);
        refresher.refresh("FUND-A");
        live.failing(ProviderException.Reason.UNAVAILABLE);
        demo.price = new BigDecimal("650");

        QuoteBoard board = refresher.refresh("FUND-A");

        assertThat(board.lines().get(0).provider()).isEqualTo("demo");
        assertThat(board.lines().get(0).changePct()).isNull();
    }
}
