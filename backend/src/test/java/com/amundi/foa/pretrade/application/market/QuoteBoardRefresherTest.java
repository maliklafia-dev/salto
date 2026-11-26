package com.amundi.foa.pretrade.application.market;

import static com.amundi.foa.pretrade.application.market.MarketTestKit.ASML;
import static com.amundi.foa.pretrade.application.market.MarketTestKit.TTE;
import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.application.market.MarketTestKit.FakeProvider;
import com.amundi.foa.pretrade.application.market.MarketTestKit.MutableClock;
import com.amundi.foa.pretrade.domain.market.DataKind;
import com.amundi.foa.pretrade.domain.market.Freshness;
import com.amundi.foa.pretrade.domain.market.MarketDataProvider;
import com.amundi.foa.pretrade.domain.market.MarketEvent;
import com.amundi.foa.pretrade.domain.market.MarketEvent.QuoteBoard;
import com.amundi.foa.pretrade.domain.market.MarketEvent.QuoteLine;
import com.amundi.foa.pretrade.domain.model.BenchmarkId;
import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.model.Portfolio;
import com.amundi.foa.pretrade.domain.model.PortfolioId;
import com.amundi.foa.pretrade.domain.model.Position;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class QuoteBoardRefresherTest {

    private final MutableClock clock = new MutableClock();
    private final FakeProvider live = new FakeProvider("yahoo", true);
    private final List<MarketEvent> published = new ArrayList<>();
    private final Portfolio fund = new Portfolio(PortfolioId.of("FUND-A"), "Fund A", BenchmarkId.of("BENCH"), Money.eur("1000"),
            List.of(new Position(ASML.id(), Money.eur("5000")), new Position(TTE.id(), Money.eur("3000"))));

    private QuoteBoardRefresher refresher() {
        Map<DataKind, List<MarketDataProvider>> chains = new EnumMap<>(DataKind.class);
        Map<DataKind, Duration> ttl = new EnumMap<>(DataKind.class);
        for (DataKind kind : DataKind.values()) {
            chains.put(kind, List.of(live));
            ttl.put(kind, Duration.ofSeconds(1));
        }
        MarketDataService market = new MarketDataService(MarketTestKit.catalog(ASML, TTE), chains, Map.of(), ttl,
                StalenessPolicy.defaults(), clock);
        return new QuoteBoardRefresher(id -> Optional.of(fund).filter(f -> f.id().equals(id)), MarketTestKit.catalog(ASML, TTE),
                market, published::add, clock);
    }

    @Test
    void a_refresh_publishes_the_quote_board_of_the_fund_holdings_with_provider_and_freshness() {
        QuoteBoard board = refresher().refresh("FUND-A");

        assertThat(published).containsExactly(board);
        assertThat(board.lines()).extracting(QuoteLine::instrumentId).containsExactly("ASML.AS", "TTE.PA");
        assertThat(board.lines()).allSatisfy(line -> {
            assertThat(line.provider()).isEqualTo("yahoo");
            assertThat(line.freshness()).isEqualTo(Freshness.LIVE);
            assertThat(line.changePct()).isNull();
        });
    }

    @Test
    void the_second_refresh_reports_the_change_since_the_previous_one() {
        QuoteBoardRefresher refresher = refresher();
        refresher.refresh("FUND-A");
        live.price = new BigDecimal("736.575");
        clock.advance(Duration.ofSeconds(5));

        QuoteBoard board = refresher.refresh("FUND-A");

        assertThat(board.lines().get(0).changePct()).isEqualByComparingTo("5.00");
    }

    @Test
    void the_board_without_refresh_is_the_same_snapshot_and_publishes_nothing() {
        QuoteBoard board = refresher().board("FUND-A");

        assertThat(board.lines()).hasSize(2);
        assertThat(published).isEmpty();
    }
}
