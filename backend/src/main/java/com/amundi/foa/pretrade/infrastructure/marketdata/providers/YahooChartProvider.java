package com.amundi.foa.pretrade.infrastructure.marketdata.providers;

import com.amundi.foa.pretrade.domain.market.DailyClose;
import com.amundi.foa.pretrade.domain.market.DataKind;
import com.amundi.foa.pretrade.domain.market.Fundamentals;
import com.amundi.foa.pretrade.domain.market.MarketDataProvider;
import com.amundi.foa.pretrade.domain.market.NewsItem;
import com.amundi.foa.pretrade.domain.market.PriceHistory;
import com.amundi.foa.pretrade.domain.market.Provenance;
import com.amundi.foa.pretrade.domain.market.ProviderException;
import com.amundi.foa.pretrade.domain.market.Quote;
import com.amundi.foa.pretrade.domain.model.Instrument;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Daily closes and the last market price from the keyless Yahoo chart endpoint; instrument ids already use Yahoo
 * symbols, except US listings whose venue suffix is dropped. London prices quoted in pence are converted to pounds.
 * Unofficial: coverage and format are checked by the provider probe.
 */
public class YahooChartProvider implements MarketDataProvider {

    private final HttpFetcher http;
    private final Clock clock;

    public YahooChartProvider(HttpFetcher http, Clock clock) {
        this.http = http;
        this.clock = clock;
    }

    @Override
    public String name() {
        return "yahoo";
    }

    @Override
    public boolean live() {
        return true;
    }

    @Override
    public boolean isConfigured() {
        return true;
    }

    @Override
    public Set<DataKind> kinds() {
        return Set.of(DataKind.DAILY_CLOSES, DataKind.QUOTE);
    }

    @Override
    public Optional<Quote> quote(Instrument instrument) {
        return chart(instrument, "5d").flatMap(result -> {
            JsonNode meta = result.path("meta");
            BigDecimal price = pounds(JsonSupport.positive(meta.get("regularMarketPrice")), meta);
            JsonNode time = meta.get("regularMarketTime");
            if (price == null || time == null || !time.isNumber()) {
                return Optional.empty();
            }
            Instant asOf = Instant.ofEpochSecond(time.asLong());
            String currency = isPence(meta) ? "GBP" : meta.path("currency").asText(instrument.currency());
            return Optional.of(new Quote(instrument.id(), price, currency, new Provenance(name(), true, notFuture(asOf))));
        });
    }

    @Override
    public Optional<PriceHistory> dailyCloses(Instrument instrument, int days) {
        return chart(instrument, range(days)).flatMap(result -> {
            JsonNode timestamps = result.path("timestamp");
            JsonNode closes = result.path("indicators").path("quote").path(0).path("close");
            ZoneOffset exchangeOffset = ZoneOffset.ofTotalSeconds((int) result.path("meta").path("gmtoffset").asLong(0));
            List<DailyClose> history = new ArrayList<>();
            for (int index = 0; index < timestamps.size() && index < closes.size(); index++) {
                BigDecimal close = pounds(JsonSupport.positive(closes.get(index)), result.path("meta"));
                if (close != null) {
                    Instant at = notFuture(Instant.ofEpochSecond(timestamps.get(index).asLong()));
                    history.add(new DailyClose(LocalDate.ofInstant(at, exchangeOffset), close));
                }
            }
            if (history.isEmpty()) {
                return Optional.empty();
            }
            List<DailyClose> recent = history.subList(Math.max(0, history.size() - days), history.size());
            Instant closeTime = recent.get(recent.size() - 1).date().atTime(17, 30).toInstant(ZoneOffset.UTC);
            Instant asOf = closeTime.isAfter(clock.instant()) ? clock.instant() : closeTime;
            return Optional.of(new PriceHistory(instrument.id(), recent, new Provenance(name(), true, asOf)));
        });
    }

    private Optional<JsonNode> chart(Instrument instrument, String range) {
        String symbol = URLEncoder.encode(ListingConventions.providerSymbol(instrument.id().value()), StandardCharsets.UTF_8);
        String body = http.get(URI.create("https://query1.finance.yahoo.com/v8/finance/chart/" + symbol
                + "?range=" + range + "&interval=1d"), Map.of());
        if (body == null) {
            return Optional.empty();
        }
        JsonNode result = JsonSupport.read(body).path("chart").path("result").path(0);
        return result.isMissingNode() || result.isNull() ? Optional.empty() : Optional.of(result);
    }

    private static boolean isPence(JsonNode meta) {
        String currency = meta.path("currency").asText("");
        return "GBp".equals(currency) || "GBX".equalsIgnoreCase(currency);
    }

    private static BigDecimal pounds(BigDecimal price, JsonNode meta) {
        return price != null && isPence(meta) ? ListingConventions.penceToPounds(price) : price;
    }

    private Instant notFuture(Instant instant) {
        if (instant.isAfter(clock.instant().plusSeconds(3600))) {
            throw new ProviderException(ProviderException.Reason.INVALID_PAYLOAD, "Date in the future");
        }
        return instant.isAfter(clock.instant()) ? clock.instant() : instant;
    }

    private static String range(int days) {
        if (days <= 5) {
            return "5d";
        }
        if (days <= 22) {
            return "1mo";
        }
        if (days <= 65) {
            return "3mo";
        }
        if (days <= 130) {
            return "6mo";
        }
        if (days <= 260) {
            return "1y";
        }
        return days <= 520 ? "2y" : "5y";
    }

    @Override
    public List<NewsItem> news(Instrument instrument, int days) {
        return List.of();
    }

    @Override
    public Optional<Fundamentals> fundamentals(Instrument instrument) {
        return Optional.empty();
    }
}
