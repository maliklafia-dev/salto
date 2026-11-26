package com.amundi.foa.pretrade.application.service;

import com.amundi.foa.pretrade.application.port.in.ExposureBreakdown;
import com.amundi.foa.pretrade.application.port.in.LookThroughExposureQuery;
import com.amundi.foa.pretrade.application.port.in.PortfolioOverview;
import com.amundi.foa.pretrade.application.port.in.PortfolioOverviewQuery;
import com.amundi.foa.pretrade.domain.lookthrough.ExposureReport;
import com.amundi.foa.pretrade.domain.lookthrough.ExposureType;
import com.amundi.foa.pretrade.domain.lookthrough.LookThroughEngine;
import com.amundi.foa.pretrade.domain.model.Portfolio;
import com.amundi.foa.pretrade.domain.model.Weight;
import com.amundi.foa.pretrade.domain.port.InstrumentCatalog;
import com.amundi.foa.pretrade.domain.simulation.SimulationEngine;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class PortfolioQueryService implements PortfolioOverviewQuery, LookThroughExposureQuery {

    private final PreTradeContextLoader contextLoader;
    private final InstrumentCatalog catalog;
    private final LookThroughEngine lookThrough;
    private final SimulationEngine simulation;

    public PortfolioQueryService(PreTradeContextLoader contextLoader, InstrumentCatalog catalog,
                                 LookThroughEngine lookThrough, SimulationEngine simulation) {
        this.contextLoader = Objects.requireNonNull(contextLoader, "contextLoader");
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.lookThrough = Objects.requireNonNull(lookThrough, "lookThrough");
        this.simulation = Objects.requireNonNull(simulation, "simulation");
    }

    @Override
    public PortfolioOverview overview(String portfolioId) {
        PreTradeContext context = contextLoader.load(portfolioId);
        Portfolio portfolio = context.portfolio();
        List<PortfolioOverview.Holding> holdings = portfolio.positions().stream()
                .map(position -> new PortfolioOverview.Holding(catalog.get(position.instrumentId()), position.marketValue(),
                        portfolio.weightOf(position.instrumentId()), context.benchmark().weightOf(position.instrumentId())))
                .sorted(Comparator.comparing(PortfolioOverview.Holding::weight).reversed())
                .toList();
        return new PortfolioOverview(portfolio, context.benchmark(), context.mandate().name(), holdings,
                lookThrough.breakdown(portfolio, ExposureType.SECTOR), benchmarkSectors(context),
                simulation.metrics(portfolio, context.benchmark()));
    }

    private Map<String, Weight> benchmarkSectors(PreTradeContext context) {
        Map<String, Weight> sectors = new java.util.HashMap<>();
        context.benchmark().weights().forEach((id, weight) ->
                sectors.merge(catalog.get(id).sector().name(), weight, Weight::plus));
        return sectors.entrySet().stream()
                .sorted(Map.Entry.<String, Weight>comparingByValue().reversed())
                .collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, Weight::plus,
                        java.util.LinkedHashMap::new));
    }

    @Override
    public ExposureReport exposure(String portfolioId, String exposureType, String exposureValue) {
        ExposureType type = ExposureCriteria.type(exposureType);
        String value = ExposureCriteria.value(type, exposureValue);
        return lookThrough.exposure(contextLoader.load(portfolioId).portfolio(), type, value);
    }

    @Override
    public ExposureBreakdown breakdown(String portfolioId, String exposureType) {
        ExposureType type = ExposureCriteria.type(exposureType);
        return new ExposureBreakdown(type, lookThrough.breakdown(contextLoader.load(portfolioId).portfolio(), type));
    }
}
