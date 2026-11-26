package com.amundi.foa.pretrade.application.port.in;

import com.amundi.foa.pretrade.application.market.ProviderStatus;
import com.amundi.foa.pretrade.domain.market.Fundamentals;
import com.amundi.foa.pretrade.domain.market.NewsItem;
import com.amundi.foa.pretrade.domain.market.PriceHistory;
import com.amundi.foa.pretrade.domain.market.Quote;
import com.amundi.foa.pretrade.domain.market.Sourced;
import com.amundi.foa.pretrade.domain.model.InstrumentId;
import java.util.List;

public interface MarketDataQuery {

    Sourced<Quote> quote(InstrumentId instrument);

    Sourced<PriceHistory> dailyCloses(InstrumentId instrument, int days);

    Sourced<List<NewsItem>> news(InstrumentId instrument, int days);

    Sourced<Fundamentals> fundamentals(InstrumentId instrument);

    List<ProviderStatus> providers();
}
