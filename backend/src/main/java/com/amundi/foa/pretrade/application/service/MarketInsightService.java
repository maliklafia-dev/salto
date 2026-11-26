package com.amundi.foa.pretrade.application.service;

import com.amundi.foa.pretrade.application.NotFoundException;
import com.amundi.foa.pretrade.application.port.in.MarketDataQuery;
import com.amundi.foa.pretrade.application.port.in.MarketInsightQuery;
import com.amundi.foa.pretrade.domain.market.DailyClose;
import com.amundi.foa.pretrade.domain.market.Freshness;
import com.amundi.foa.pretrade.domain.market.FundamentalMetric;
import com.amundi.foa.pretrade.domain.market.Fundamentals;
import com.amundi.foa.pretrade.domain.market.NewsItem;
import com.amundi.foa.pretrade.domain.market.PriceHistory;
import com.amundi.foa.pretrade.domain.market.Sourced;
import com.amundi.foa.pretrade.domain.model.AssetType;
import com.amundi.foa.pretrade.domain.model.Instrument;
import com.amundi.foa.pretrade.domain.model.InstrumentId;
import com.amundi.foa.pretrade.domain.model.Portfolio;
import com.amundi.foa.pretrade.domain.model.PortfolioId;
import com.amundi.foa.pretrade.domain.model.Position;
import com.amundi.foa.pretrade.domain.port.InstrumentCatalog;
import com.amundi.foa.pretrade.domain.port.PortfolioRepository;
import com.amundi.foa.pretrade.domain.technical.TechnicalIndicators;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Sourced market insights for the news, fundamental and technical agents: one instrument, or the largest direct
 * holdings of a fund when no instrument is given.
 */
public class MarketInsightService implements MarketInsightQuery {

    private static final int NEWS_ITEMS = 5;
    private static final int TECHNICAL_DAYS = 261;

    private final PortfolioRepository portfolios;
    private final InstrumentCatalog catalog;
    private final MarketDataQuery market;

    public MarketInsightService(PortfolioRepository portfolios, InstrumentCatalog catalog, MarketDataQuery market) {
        this.portfolios = portfolios;
        this.catalog = catalog;
        this.market = market;
    }

    @Override
    public List<InstrumentNews> news(String portfolioId, String instrumentId, int days) {
        return instruments(portfolioId, instrumentId, NEWS_HOLDINGS).stream().map(instrument -> {
            Sourced<List<NewsItem>> news = market.news(instrument.id(), days);
            List<NewsItem> items = news.value().stream().sorted(Comparator.comparing(NewsItem::publishedAt).reversed())
                    .limit(NEWS_ITEMS).toList();
            return new InstrumentNews(instrument.id().value(), instrument.name(), news.provider(), news.freshness(), news.asOf(), items);
        }).toList();
    }

    @Override
    public List<FundamentalLine> fundamentals(String portfolioId, String instrumentId) {
        Map<String, List<Sourced<Fundamentals>>> peersBySector = new HashMap<>();
        return instruments(portfolioId, instrumentId, ANALYSED_HOLDINGS).stream().map(instrument -> {
            Sourced<Fundamentals> fundamentals = market.fundamentals(instrument.id());
            boolean demo = fundamentals.freshness() == Freshness.DEMO;
            List<Sourced<Fundamentals>> sectorPeers = peersBySector.computeIfAbsent(instrument.sector().name(), sector ->
                    catalog.all().stream().filter(peer -> peer.type() == AssetType.EQUITY && peer.sector() == instrument.sector())
                            .map(peer -> market.fundamentals(peer.id())).toList());
            List<Sourced<Fundamentals>> comparableSources = sectorPeers.stream()
                    .filter(peer -> (peer.freshness() == Freshness.DEMO) == demo).toList();
            List<Fundamentals> comparable = comparableSources.stream().map(Sourced::value).toList();
            List<FundamentalSource> peerSources = comparableSources.stream().map(peer -> new FundamentalSource(
                    peer.value().instrument().value(), peer.provider(), peer.freshness(), peer.asOf())).toList();
            Map<FundamentalMetric, BigDecimal> medians = new EnumMap<>(FundamentalMetric.class);
            for (FundamentalMetric metric : FundamentalMetric.values()) {
                List<BigDecimal> values = comparable.stream().map(peer -> peer.metric(metric)).flatMap(Optional::stream).sorted().toList();
                if (!values.isEmpty()) {
                    medians.put(metric, median(values));
                }
            }
            return new FundamentalLine(instrument.id().value(), instrument.name(), instrument.sector().name(), fundamentals.provider(),
                    fundamentals.freshness(), fundamentals.asOf(), fundamentals.value().metrics(), medians, comparable.size(),
                    demo ? "DEMO_PEERS" : "LIVE_PEERS", peerSources);
        }).toList();
    }

    @Override
    public List<TechnicalLine> technicals(String portfolioId, String instrumentId) {
        return instruments(portfolioId, instrumentId, ANALYSED_HOLDINGS).stream().map(instrument -> {
            Sourced<PriceHistory> history = market.dailyCloses(instrument.id(), TECHNICAL_DAYS);
            List<Double> closes = history.value().closes().stream().map(DailyClose::close).map(BigDecimal::doubleValue).toList();
            return new TechnicalLine(instrument.id().value(), instrument.name(), history.provider(), history.freshness(), history.asOf(),
                    TechnicalIndicators.of(closes));
        }).toList();
    }

    private List<Instrument> instruments(String portfolioId, String instrumentId, int largest) {
        if (instrumentId != null && !instrumentId.isBlank()) {
            return List.of(catalog.get(InstrumentId.of(instrumentId)));
        }
        Portfolio portfolio = portfolios.findById(PortfolioId.of(portfolioId))
                .orElseThrow(() -> new NotFoundException("Unknown portfolio: " + portfolioId));
        List<Instrument> holdings = new ArrayList<>();
        portfolio.positions().stream()
                .sorted(Comparator.comparing((Position position) -> position.marketValue().amount()).reversed())
                .map(position -> catalog.get(position.instrumentId()))
                .filter(instrument -> instrument.type() == AssetType.EQUITY)
                .limit(largest)
                .forEach(holdings::add);
        return holdings;
    }

    private static BigDecimal median(List<BigDecimal> sorted) {
        int size = sorted.size();
        return size % 2 == 1 ? sorted.get(size / 2)
                : sorted.get(size / 2 - 1).add(sorted.get(size / 2)).divide(BigDecimal.valueOf(2), MathContext.DECIMAL64);
    }
}
