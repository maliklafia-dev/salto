package com.amundi.foa.pretrade.infrastructure.marketdata.providers;

import com.amundi.foa.pretrade.domain.market.DataKind;
import com.amundi.foa.pretrade.domain.market.FundamentalMetric;
import com.amundi.foa.pretrade.domain.market.Fundamentals;
import com.amundi.foa.pretrade.domain.market.MarketDataProvider;
import com.amundi.foa.pretrade.domain.market.NewsItem;
import com.amundi.foa.pretrade.domain.market.PriceHistory;
import com.amundi.foa.pretrade.domain.market.Provenance;
import com.amundi.foa.pretrade.domain.market.Quote;
import com.amundi.foa.pretrade.domain.model.Instrument;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Market news and basic financials from Finnhub. The key is sent as a header. The free tier covers US listings and
 * general news; refused calls mean no coverage and hand over to the next provider.
 */
public class FinnhubProvider implements MarketDataProvider {

    private static final String BASE = "https://finnhub.io/api/v1";
    private static final Map<String, FundamentalMetric> METRICS = Map.of(
            "peTTM", FundamentalMetric.PRICE_EARNINGS,
            "netProfitMarginTTM", FundamentalMetric.NET_MARGIN_PCT,
            "totalDebt/totalEquityQuarterly", FundamentalMetric.DEBT_TO_EQUITY,
            "revenueGrowthTTMYoy", FundamentalMetric.REVENUE_GROWTH_PCT,
            "dividendYieldIndicatedAnnual", FundamentalMetric.DIVIDEND_YIELD_PCT,
            "roeTTM", FundamentalMetric.RETURN_ON_EQUITY_PCT);

    private static final Duration NEWS_REUSE = Duration.ofMinutes(5);

    private final HttpFetcher http;
    private final String apiKey;
    private final Clock clock;
    private String newsBody;
    private Instant newsFetchedAt = Instant.EPOCH;

    public FinnhubProvider(HttpFetcher http, String apiKey, Clock clock) {
        this.http = http;
        this.apiKey = apiKey == null ? "" : apiKey.strip();
        this.clock = clock;
    }

    @Override
    public String name() {
        return "finnhub";
    }

    @Override
    public boolean live() {
        return true;
    }

    @Override
    public boolean isConfigured() {
        return !apiKey.isEmpty();
    }

    @Override
    public Set<DataKind> kinds() {
        return Set.of(DataKind.NEWS, DataKind.FUNDAMENTALS);
    }

    @Override
    public List<NewsItem> news(Instrument instrument, int days) {
        String body = generalNews();
        if (body == null) {
            return List.of();
        }
        Instant since = clock.instant().minus(Duration.ofDays(days));
        Provenance provenance = new Provenance(name(), true, clock.instant());
        List<NewsItem> items = new ArrayList<>();
        for (JsonNode node : JsonSupport.read(body)) {
            String headline = node.path("headline").asText("");
            Instant published = Instant.ofEpochSecond(node.path("datetime").asLong(0));
            if (headline.isBlank() || published.isBefore(since) || !mentions(headline + " " + node.path("summary").asText(""), instrument)) {
                continue;
            }
            items.add(new NewsItem("finnhub-" + node.path("id").asText(), headline, node.path("summary").asText(""),
                    node.path("url").asText(""), node.path("source").asText(""), published, null,
                    new Provenance(name(), true, published.isAfter(provenance.asOf()) ? provenance.asOf() : published)));
        }
        return items;
    }

    private synchronized String generalNews() {
        Instant now = clock.instant();
        if (newsBody == null || newsFetchedAt.plus(NEWS_REUSE).isBefore(now)) {
            newsBody = http.get(URI.create(BASE + "/news?category=general"), headers());
            newsFetchedAt = now;
        }
        return newsBody;
    }

    @Override
    public Optional<Fundamentals> fundamentals(Instrument instrument) {
        String symbol = URLEncoder.encode(ListingConventions.providerSymbol(instrument.id().value()), StandardCharsets.UTF_8);
        String body = http.get(URI.create(BASE + "/stock/metric?symbol=" + symbol + "&metric=all"), headers());
        if (body == null) {
            return Optional.empty();
        }
        JsonNode metric = JsonSupport.read(body).path("metric");
        Map<FundamentalMetric, BigDecimal> values = new EnumMap<>(FundamentalMetric.class);
        METRICS.forEach((field, target) -> {
            BigDecimal value = JsonSupport.number(metric.get(field));
            if (value != null) {
                values.put(target, value);
            }
        });
        return values.isEmpty() ? Optional.empty()
                : Optional.of(new Fundamentals(instrument.id(), values, new Provenance(name(), true, clock.instant())));
    }

    private Map<String, String> headers() {
        return Map.of("X-Finnhub-Token", apiKey);
    }

    private static boolean mentions(String text, Instrument instrument) {
        String haystack = text.toLowerCase(Locale.ROOT);
        String issuer = instrument.issuer().toLowerCase(Locale.ROOT);
        String firstWord = instrument.name().split("\\s+")[0].toLowerCase(Locale.ROOT);
        return haystack.contains(issuer) || firstWord.length() > 3 && haystack.contains(firstWord);
    }

    @Override
    public Optional<Quote> quote(Instrument instrument) {
        return Optional.empty();
    }

    @Override
    public Optional<PriceHistory> dailyCloses(Instrument instrument, int days) {
        return Optional.empty();
    }
}
