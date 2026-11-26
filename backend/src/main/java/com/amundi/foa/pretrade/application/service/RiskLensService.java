package com.amundi.foa.pretrade.application.service;

import com.amundi.foa.pretrade.application.port.in.MarketDataQuery;
import com.amundi.foa.pretrade.application.port.in.OrderRequest;
import com.amundi.foa.pretrade.application.port.in.RiskLensQuery;
import com.amundi.foa.pretrade.application.port.in.RiskLensReport;
import com.amundi.foa.pretrade.application.port.in.RiskLensReport.CorrelationPair;
import com.amundi.foa.pretrade.application.port.in.RiskLensReport.SeriesSource;
import com.amundi.foa.pretrade.domain.lookthrough.ExposureType;
import com.amundi.foa.pretrade.domain.lookthrough.LookThroughEngine;
import com.amundi.foa.pretrade.domain.market.PriceHistory;
import com.amundi.foa.pretrade.domain.market.Sourced;
import com.amundi.foa.pretrade.domain.model.Benchmark;
import com.amundi.foa.pretrade.domain.model.InstrumentId;
import com.amundi.foa.pretrade.domain.model.Portfolio;
import com.amundi.foa.pretrade.domain.model.Position;
import com.amundi.foa.pretrade.domain.model.Sector;
import com.amundi.foa.pretrade.domain.port.InstrumentCatalog;
import com.amundi.foa.pretrade.domain.risk.AlignedReturns;
import com.amundi.foa.pretrade.domain.risk.RiskMetrics;
import com.amundi.foa.pretrade.domain.risk.RiskStatistics;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Market risk of a fund before and after proposed orders, from the sourced daily prices of its holdings and of its
 * benchmark constituents, aligned on their common dates.
 */
public class RiskLensService implements RiskLensQuery {

    private static final int CORRELATED_HOLDINGS = 10;

    private final PreTradeContextLoader contextLoader;
    private final OrderRequestTranslator translator;
    private final LookThroughEngine lookThrough;
    private final InstrumentCatalog catalog;
    private final MarketDataQuery market;

    public RiskLensService(PreTradeContextLoader contextLoader, OrderRequestTranslator translator, LookThroughEngine lookThrough,
                           InstrumentCatalog catalog, MarketDataQuery market) {
        this.contextLoader = contextLoader;
        this.translator = translator;
        this.lookThrough = lookThrough;
        this.catalog = catalog;
        this.market = market;
    }

    @Override
    public RiskLensReport riskLens(String portfolioId, List<OrderRequest> orders) {
        PreTradeContext context = contextLoader.load(portfolioId);
        Portfolio before = context.portfolio();
        Portfolio after = orders == null || orders.isEmpty() ? before : before.apply(translator.translate(orders));
        Benchmark benchmark = context.benchmark();
        Set<InstrumentId> instruments = new LinkedHashSet<>();
        before.positions().forEach(position -> instruments.add(position.instrumentId()));
        after.positions().forEach(position -> instruments.add(position.instrumentId()));
        instruments.addAll(benchmark.weights().keySet());
        List<PriceHistory> histories = new ArrayList<>();
        List<SeriesSource> sources = new ArrayList<>();
        for (InstrumentId instrument : instruments) {
            catalog.get(instrument);
            Sourced<PriceHistory> history = market.dailyCloses(instrument, RiskLensReport.REQUESTED_DAYS);
            histories.add(history.value());
            sources.add(new SeriesSource(instrument.value(), history.provider(), history.freshness(), history.asOf(),
                    history.value().size()));
        }
        AlignedReturns aligned = AlignedReturns.of(histories);
        if (aligned.observations() < RiskLensReport.MIN_OBSERVATIONS) {
            return new RiskLensReport(portfolioId, RiskLensReport.Status.INSUFFICIENT_DATA, aligned.observations(), null, null,
                    sources, List.of());
        }
        double[] benchmarkReturns = aligned.weighted(benchmarkWeights(benchmark));
        RiskMetrics beforeMetrics = RiskMetrics.compute(aligned.weighted(holdingWeights(before)), benchmarkReturns, sectorWeights(before));
        RiskMetrics afterMetrics = after == before ? beforeMetrics
                : RiskMetrics.compute(aligned.weighted(holdingWeights(after)), benchmarkReturns, sectorWeights(after));
        return new RiskLensReport(portfolioId, RiskLensReport.Status.OK, aligned.observations(), beforeMetrics, afterMetrics,
                sources, correlations(after, aligned));
    }

    private static Map<InstrumentId, Double> holdingWeights(Portfolio portfolio) {
        Map<InstrumentId, Double> weights = new LinkedHashMap<>();
        for (Position position : portfolio.positions()) {
            weights.put(position.instrumentId(), portfolio.weightOf(position.instrumentId()).fraction().doubleValue());
        }
        return weights;
    }

    private static Map<InstrumentId, Double> benchmarkWeights(Benchmark benchmark) {
        Map<InstrumentId, Double> weights = new LinkedHashMap<>();
        benchmark.weights().forEach((instrument, weight) -> weights.put(instrument, weight.fraction().doubleValue()));
        return weights;
    }

    private Map<Sector, Double> sectorWeights(Portfolio portfolio) {
        Map<Sector, Double> weights = new EnumMap<>(Sector.class);
        lookThrough.breakdown(portfolio, ExposureType.SECTOR)
                .forEach((sector, weight) -> weights.merge(Sector.valueOf(sector), weight.fraction().doubleValue(), Double::sum));
        return weights;
    }

    private static List<CorrelationPair> correlations(Portfolio portfolio, AlignedReturns aligned) {
        List<InstrumentId> largest = portfolio.positions().stream()
                .sorted(Comparator.comparing((Position position) -> position.marketValue().amount()).reversed())
                .limit(CORRELATED_HOLDINGS).map(Position::instrumentId).toList();
        List<CorrelationPair> pairs = new ArrayList<>();
        for (int left = 0; left < largest.size(); left++) {
            for (int right = left + 1; right < largest.size(); right++) {
                pairs.add(new CorrelationPair(largest.get(left).value(), largest.get(right).value(), RiskStatistics.correlation(
                        aligned.returns().get(largest.get(left)), aligned.returns().get(largest.get(right)))));
            }
        }
        return pairs;
    }
}
