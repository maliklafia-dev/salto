package com.amundi.foa.pretrade.application.market;

import com.amundi.foa.pretrade.application.NotFoundException;
import com.amundi.foa.pretrade.application.port.in.MarketDataQuery;
import com.amundi.foa.pretrade.domain.market.MarketEvent.QuoteBoard;
import com.amundi.foa.pretrade.domain.market.MarketEvent.QuoteLine;
import com.amundi.foa.pretrade.domain.market.MarketEventPublisher;
import com.amundi.foa.pretrade.domain.market.Quote;
import com.amundi.foa.pretrade.domain.market.Sourced;
import com.amundi.foa.pretrade.domain.model.Instrument;
import com.amundi.foa.pretrade.domain.model.Portfolio;
import com.amundi.foa.pretrade.domain.model.PortfolioId;
import com.amundi.foa.pretrade.domain.model.Position;
import com.amundi.foa.pretrade.domain.port.InstrumentCatalog;
import com.amundi.foa.pretrade.domain.port.PortfolioRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Builds the quote board of a fund (direct holdings) and publishes it, remembering the previous prices to report the
 * change since the last refresh. A change is only reported between two quotes of the same provider.
 */
public final class QuoteBoardRefresher {

    private final PortfolioRepository portfolios;
    private final InstrumentCatalog catalog;
    private final MarketDataQuery market;
    private final MarketEventPublisher publisher;
    private final Clock clock;
    private final Map<String, Quote> previousQuotes = new ConcurrentHashMap<>();

    public QuoteBoardRefresher(PortfolioRepository portfolios, InstrumentCatalog catalog, MarketDataQuery market,
                               MarketEventPublisher publisher, Clock clock) {
        this.portfolios = portfolios;
        this.catalog = catalog;
        this.market = market;
        this.publisher = publisher;
        this.clock = clock;
    }

    public void requireFund(String portfolioId) {
        if (portfolios.findById(PortfolioId.of(portfolioId)).isEmpty()) {
            throw new NotFoundException("Unknown portfolio: " + portfolioId);
        }
    }

    public QuoteBoard board(String portfolioId) {
        Portfolio portfolio = portfolios.findById(PortfolioId.of(portfolioId))
                .orElseThrow(() -> new NotFoundException("Unknown portfolio: " + portfolioId));
        List<QuoteLine> lines = portfolio.positions().stream().map(Position::instrumentId).map(catalog::get)
                .map(instrument -> line(portfolioId, instrument, false)).toList();
        return new QuoteBoard(portfolioId, clock.instant(), lines);
    }

    public QuoteBoard refresh(String portfolioId) {
        Portfolio portfolio = portfolios.findById(PortfolioId.of(portfolioId))
                .orElseThrow(() -> new NotFoundException("Unknown portfolio: " + portfolioId));
        List<QuoteLine> lines = portfolio.positions().stream().map(Position::instrumentId).map(catalog::get)
                .map(instrument -> line(portfolioId, instrument, true)).toList();
        QuoteBoard board = new QuoteBoard(portfolioId, clock.instant(), lines);
        publisher.publish(board);
        return board;
    }

    private QuoteLine line(String portfolioId, Instrument instrument, boolean remember) {
        Sourced<Quote> quote = market.quote(instrument.id());
        BigDecimal price = quote.value().price();
        String key = portfolioId + "|" + instrument.id().value();
        Quote previous = previousQuotes.get(key);
        BigDecimal change = previous == null || !previous.provenance().provider().equals(quote.provider()) ? null
                : price.subtract(previous.price()).multiply(BigDecimal.valueOf(100)).divide(previous.price(), 2, RoundingMode.HALF_UP);
        if (remember) {
            previousQuotes.put(key, quote.value());
        }
        return new QuoteLine(instrument.id().value(), instrument.name(), price, quote.value().currency(), quote.provider(),
                quote.freshness(), quote.asOf(), change);
    }
}
