package com.amundi.foa.pretrade.domain.market;

import com.amundi.foa.pretrade.domain.model.Instrument;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * A source of market data. An empty result means the provider has no data for the request; a
 * {@link ProviderException} means it failed.
 */
public interface MarketDataProvider {

    String name();

    boolean live();

    boolean isConfigured();

    Set<DataKind> kinds();

    Optional<Quote> quote(Instrument instrument);

    Optional<PriceHistory> dailyCloses(Instrument instrument, int days);

    List<NewsItem> news(Instrument instrument, int days);

    Optional<Fundamentals> fundamentals(Instrument instrument);
}
