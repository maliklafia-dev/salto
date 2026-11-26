package com.amundi.foa.pretrade.infrastructure.marketdata.providers;

import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.domain.market.FundamentalMetric;
import com.amundi.foa.pretrade.domain.market.NewsItem;
import com.amundi.foa.pretrade.domain.market.PriceHistory;
import com.amundi.foa.pretrade.domain.model.AssetType;
import com.amundi.foa.pretrade.domain.model.Instrument;
import com.amundi.foa.pretrade.domain.model.InstrumentId;
import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.model.Sector;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DemoMarketDataProviderTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-02T10:00:00Z"), ZoneOffset.UTC);
    private static final Instrument TTE = new Instrument(InstrumentId.of("TTE.PA"), "TotalEnergies", "TotalEnergies",
            AssetType.EQUITY, Sector.ENERGY, "FR", "EUR", Money.eur("60"), new BigDecimal("400"), new BigDecimal("0.24"), Set.of());

    private final DemoMarketDataProvider demo = new DemoMarketDataProvider(CLOCK);

    @Test
    void the_demo_history_is_deterministic_ends_at_the_reference_price_and_skips_week_ends() {
        PriceHistory first = demo.dailyCloses(TTE, 260).orElseThrow();
        PriceHistory second = new DemoMarketDataProvider(CLOCK).dailyCloses(TTE, 260).orElseThrow();

        assertThat(first.closes()).isEqualTo(second.closes());
        assertThat(first.size()).isEqualTo(260);
        assertThat(first.last().close()).isEqualByComparingTo("60");
        assertThat(first.closes()).allSatisfy(close -> assertThat(close.date().getDayOfWeek()).isNotIn(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY));
        assertThat(first.last().date()).isEqualTo(java.time.LocalDate.parse("2026-10-30"));
        assertThat(first.provenance().live()).isFalse();
    }

    @Test
    void the_demo_volatility_is_close_to_the_instrument_volatility() {
        List<BigDecimal> closes = demo.dailyCloses(TTE, 260).orElseThrow().closes().stream().map(c -> c.close()).toList();
        double sum = 0;
        double sumSquares = 0;
        for (int i = 1; i < closes.size(); i++) {
            double r = Math.log(closes.get(i).doubleValue() / closes.get(i - 1).doubleValue());
            sum += r;
            sumSquares += r * r;
        }
        int n = closes.size() - 1;
        double annualised = Math.sqrt((sumSquares - sum * sum / n) / (n - 1)) * Math.sqrt(252);

        assertThat(annualised).isBetween(0.18, 0.30);
    }

    @Test
    void demo_news_and_fundamentals_are_labelled_demo_and_relate_to_the_sector() {
        List<NewsItem> news = demo.news(TTE, 7);

        assertThat(news).isNotEmpty().allSatisfy(item -> assertThat(item.provenance().provider()).isEqualTo("demo"));
        assertThat(news).anySatisfy(item -> assertThat(item.headline().toLowerCase()).containsIgnoringCase("oil"));
        assertThat(demo.fundamentals(TTE).orElseThrow().metric(FundamentalMetric.PRICE_EARNINGS)).isPresent();
    }
}
