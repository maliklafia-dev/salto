package com.amundi.foa.pretrade.infrastructure.marketdata.providers;

import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.domain.market.DailyClose;
import com.amundi.foa.pretrade.domain.market.FundamentalMetric;
import com.amundi.foa.pretrade.domain.market.Fundamentals;
import com.amundi.foa.pretrade.domain.market.NewsItem;
import com.amundi.foa.pretrade.domain.market.PriceHistory;
import com.amundi.foa.pretrade.domain.market.Quote;
import com.amundi.foa.pretrade.domain.model.AssetType;
import com.amundi.foa.pretrade.domain.model.Instrument;
import com.amundi.foa.pretrade.domain.model.InstrumentId;
import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.model.Sector;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Parsers of the JSON providers, fed with sample payloads written from each provider's documented format.
 */
class JsonProvidersTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-02T10:00:00Z"), ZoneOffset.UTC);
    private static final Instrument ASML = new Instrument(InstrumentId.of("ASML.AS"), "ASML Holding", "ASML",
            AssetType.EQUITY, Sector.INFORMATION_TECHNOLOGY, "NL", "EUR", Money.eur("700"), BigDecimal.ONE,
            new BigDecimal("0.3"), Set.of());
    private static final String KEY = "finnhub-test-key-123";

    private final List<URI> uris = new ArrayList<>();
    private final List<Map<String, String>> headers = new ArrayList<>();

    private HttpFetcher serving(String resource) {
        return (uri, sentHeaders) -> {
            uris.add(uri);
            headers.add(sentHeaders);
            return resource == null ? null : load(resource);
        };
    }

    @Test
    void yahoo_chart_data_gives_daily_closes_without_missing_days_and_the_market_price_as_quote() {
        YahooChartProvider yahoo = new YahooChartProvider(serving("yahoo-asml.json"), CLOCK);

        PriceHistory history = yahoo.dailyCloses(ASML, 30).orElseThrow();
        Quote quote = yahoo.quote(ASML).orElseThrow();

        assertThat(history.closes()).extracting(DailyClose::close).hasSize(3);
        assertThat(history.last().close()).isEqualByComparingTo("698.1");
        assertThat(quote.price()).isEqualByComparingTo("701.4");
        assertThat(quote.provenance().asOf()).isEqualTo(Instant.ofEpochSecond(1793440800));
        assertThat(uris.get(0).getHost()).isEqualTo("query1.finance.yahoo.com");
    }

    @Test
    void finnhub_sends_its_key_as_a_header_never_in_the_url() {
        FinnhubProvider finnhub = new FinnhubProvider(serving("finnhub-news.json"), KEY, CLOCK);

        List<NewsItem> news = finnhub.news(ASML, 7);

        assertThat(news).extracting(NewsItem::headline).contains("ASML wins new orders despite export rules");
        assertThat(uris.get(0).toString()).doesNotContain(KEY);
        assertThat(headers.get(0)).containsEntry("X-Finnhub-Token", KEY);
    }

    @Test
    void finnhub_metrics_map_to_fundamentals() {
        Fundamentals fundamentals = new FinnhubProvider(serving("finnhub-metric.json"), KEY, CLOCK).fundamentals(ASML).orElseThrow();

        assertThat(fundamentals.metric(FundamentalMetric.PRICE_EARNINGS)).hasValue(new BigDecimal("31.2"));
        assertThat(fundamentals.metric(FundamentalMetric.DEBT_TO_EQUITY)).hasValue(new BigDecimal("0.28"));
        assertThat(fundamentals.provenance().provider()).isEqualTo("finnhub");
    }

    @Test
    void finnhub_without_key_is_not_configured_and_refused_access_means_no_coverage() {
        assertThat(new FinnhubProvider(serving(null), "", CLOCK).isConfigured()).isFalse();
        assertThat(new FinnhubProvider(serving(null), KEY, CLOCK).fundamentals(ASML)).isEqualTo(Optional.empty());
    }

    @Test
    void gdelt_articles_become_dated_news_about_the_issuer() {
        GdeltProvider gdelt = new GdeltProvider(serving("gdelt-artlist.json"), CLOCK);

        List<NewsItem> news = gdelt.news(ASML, 7);

        assertThat(news).hasSize(2);
        assertThat(news.get(0).publishedAt()).isEqualTo(Instant.parse("2026-11-01T08:15:00Z"));
        assertThat(news.get(0).outlet()).isEqualTo("example.com");
        assertThat(uris.get(0).getHost()).isEqualTo("api.gdeltproject.org");
        assertThat(uris.get(0).getRawQuery()).contains("ASML");
    }

    private static String load(String resource) {
        try (InputStream input = JsonProvidersTest.class.getResourceAsStream("/market/" + resource)) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
