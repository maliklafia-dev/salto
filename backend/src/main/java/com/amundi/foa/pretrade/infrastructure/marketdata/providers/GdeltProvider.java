package com.amundi.foa.pretrade.infrastructure.marketdata.providers;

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
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Worldwide news about an issuer from the keyless GDELT document index (geopolitics, policy, company events).
 */
public class GdeltProvider implements MarketDataProvider {

    private static final DateTimeFormatter SEEN_DATE = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'");
    private static final int MAX_RECORDS = 10;

    private final HttpFetcher http;
    private final Clock clock;

    public GdeltProvider(HttpFetcher http, Clock clock) {
        this.http = http;
        this.clock = clock;
    }

    @Override
    public String name() {
        return "gdelt";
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
        return Set.of(DataKind.NEWS);
    }

    @Override
    public List<NewsItem> news(Instrument instrument, int days) {
        String query = URLEncoder.encode("\"" + instrument.issuer() + "\"", StandardCharsets.UTF_8);
        String body = http.get(URI.create("https://api.gdeltproject.org/api/v2/doc/doc?query=" + query
                + "&mode=artlist&format=json&maxrecords=" + MAX_RECORDS + "&timespan=" + days + "d&sort=datedesc"), Map.of());
        if (body == null) {
            return List.of();
        }
        if (!body.stripLeading().startsWith("{")) {
            if (body.toLowerCase(Locale.ROOT).contains("limit")) {
                throw new ProviderException(ProviderException.Reason.QUOTA, "GDELT asked to slow down");
            }
            return List.of();
        }
        Instant now = clock.instant();
        List<NewsItem> items = new ArrayList<>();
        for (JsonNode article : JsonSupport.read(body).path("articles")) {
            String title = article.path("title").asText("");
            Instant seen = parse(article.path("seendate").asText(""));
            if (title.isBlank() || seen == null || seen.isAfter(now.plusSeconds(3600))) {
                continue;
            }
            String url = article.path("url").asText("");
            items.add(new NewsItem("gdelt-" + Integer.toHexString(url.hashCode()), title, "", url,
                    article.path("domain").asText(""), seen, null, new Provenance(name(), true, seen.isAfter(now) ? now : seen)));
        }
        return items;
    }

    private static Instant parse(String seenDate) {
        try {
            return LocalDateTime.parse(seenDate, SEEN_DATE).toInstant(ZoneOffset.UTC);
        } catch (DateTimeParseException invalid) {
            return null;
        }
    }

    @Override
    public Optional<Quote> quote(Instrument instrument) {
        return Optional.empty();
    }

    @Override
    public Optional<PriceHistory> dailyCloses(Instrument instrument, int days) {
        return Optional.empty();
    }

    @Override
    public Optional<Fundamentals> fundamentals(Instrument instrument) {
        return Optional.empty();
    }
}
