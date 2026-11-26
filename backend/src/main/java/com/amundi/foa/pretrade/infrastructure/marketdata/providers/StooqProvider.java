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
import java.math.BigDecimal;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Daily closes from the keyless Stooq CSV download. Exchange suffixes are mapped to Stooq's own; listings without a
 * known mapping are not covered. London prices are converted from pence to pounds.
 */
public class StooqProvider implements MarketDataProvider {

    private static final Map<String, String> SUFFIXES = Map.ofEntries(Map.entry("AS", "nl"), Map.entry("DE", "de"),
            Map.entry("PA", "fr"), Map.entry("MC", "es"), Map.entry("MI", "it"), Map.entry("L", "uk"), Map.entry("SW", "ch"),
            Map.entry("BR", "be"), Map.entry("VI", "at"), Map.entry("HE", "fi"), Map.entry("OL", "no"), Map.entry("LS", "pt"));
    private static final LocalTime CLOSE_TIME_UTC = LocalTime.of(17, 30);

    private final HttpFetcher http;
    private final Clock clock;

    public StooqProvider(HttpFetcher http, Clock clock) {
        this.http = http;
        this.clock = clock;
    }

    public static String symbolOf(String instrumentId) {
        if (ListingConventions.isUsListing(instrumentId)) {
            return ListingConventions.base(instrumentId).toLowerCase(Locale.ROOT) + ".us";
        }
        int dot = instrumentId.lastIndexOf('.');
        if (dot < 1) {
            return null;
        }
        String suffix = SUFFIXES.get(instrumentId.substring(dot + 1));
        return suffix == null ? null : instrumentId.substring(0, dot).toLowerCase(Locale.ROOT) + "." + suffix;
    }

    @Override
    public String name() {
        return "stooq";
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
        return dailyCloses(instrument, 5).map(history -> new Quote(instrument.id(), history.last().close(), instrument.currency(),
                history.provenance()));
    }

    @Override
    public Optional<PriceHistory> dailyCloses(Instrument instrument, int days) {
        String symbol = symbolOf(instrument.id().value());
        if (symbol == null) {
            return Optional.empty();
        }
        String body = http.get(URI.create("https://stooq.com/q/d/l/?s=" + symbol + "&i=d"), Map.of());
        if (body == null || !body.startsWith("Date,")) {
            return Optional.empty();
        }
        List<DailyClose> closes = parse(body, ListingConventions.isLondonListing(instrument.id().value()));
        if (closes.isEmpty()) {
            return Optional.empty();
        }
        List<DailyClose> recent = closes.subList(Math.max(0, closes.size() - days), closes.size());
        LocalDate lastDate = recent.get(recent.size() - 1).date();
        Instant closeTime = lastDate.atTime(CLOSE_TIME_UTC).toInstant(ZoneOffset.UTC);
        Instant asOf = closeTime.isAfter(clock.instant()) ? clock.instant() : closeTime;
        return Optional.of(new PriceHistory(instrument.id(), recent, new Provenance(name(), true, asOf)));
    }

    private List<DailyClose> parse(String body, boolean pence) {
        LocalDate today = LocalDate.now(clock);
        List<DailyClose> closes = new ArrayList<>();
        String[] lines = body.split("\\R");
        for (int index = 1; index < lines.length; index++) {
            if (lines[index].isBlank()) {
                continue;
            }
            String[] fields = lines[index].split(",");
            try {
                LocalDate date = LocalDate.parse(fields[0]);
                BigDecimal close = new BigDecimal(fields[4]);
                if (date.isAfter(today) || close.signum() <= 0) {
                    throw new ProviderException(ProviderException.Reason.INVALID_PAYLOAD, "Invalid Stooq row");
                }
                closes.add(new DailyClose(date, pence ? ListingConventions.penceToPounds(close) : close));
            } catch (RuntimeException invalid) {
                if (invalid instanceof ProviderException providerException) {
                    throw providerException;
                }
                throw new ProviderException(ProviderException.Reason.INVALID_PAYLOAD, "Invalid Stooq row");
            }
        }
        return closes;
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
