package com.amundi.foa.pretrade.infrastructure;

import com.amundi.foa.pretrade.application.service.CapacityService;
import com.amundi.foa.pretrade.application.service.InstrumentResolver;
import com.amundi.foa.pretrade.application.service.MandateService;
import com.amundi.foa.pretrade.application.service.PortfolioCatalogService;
import com.amundi.foa.pretrade.application.service.ScenarioComparisonService;
import com.amundi.foa.pretrade.domain.scenario.ScenarioAnalyzer;
import com.amundi.foa.pretrade.domain.capacity.CapacityEngine;
import com.amundi.foa.pretrade.application.service.OrderRequestTranslator;
import com.amundi.foa.pretrade.application.service.PortfolioQueryService;
import com.amundi.foa.pretrade.application.service.PreTradeContextLoader;
import com.amundi.foa.pretrade.application.service.PreTradeService;
import com.amundi.foa.pretrade.domain.compliance.ComplianceEngine;
import com.amundi.foa.pretrade.domain.lookthrough.LookThroughEngine;
import com.amundi.foa.pretrade.domain.order.OrderDraftFactory;
import com.amundi.foa.pretrade.domain.simulation.SectorCorrelationRiskModel;
import com.amundi.foa.pretrade.domain.simulation.SimulationEngine;
import com.amundi.foa.pretrade.infrastructure.marketdata.DemoDataset;
import com.amundi.foa.pretrade.infrastructure.marketdata.InMemoryMarketData;
import com.amundi.foa.pretrade.infrastructure.view.PreTradeViewMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

/**
 * Plain-Java wiring of the demo dataset for fast tests without a Spring context.
 */
public final class DemoWiring {

    public final DemoDataset dataset = new DemoDataset();
    public final InMemoryMarketData marketData = new InMemoryMarketData(dataset);
    public final LookThroughEngine lookThrough = new LookThroughEngine(marketData);
    public final SimulationEngine simulation = new SimulationEngine(lookThrough, marketData, SectorCorrelationRiskModel.standard());
    public final ComplianceEngine compliance = new ComplianceEngine(lookThrough, marketData);
    public final PreTradeContextLoader loader = new PreTradeContextLoader(marketData, marketData, marketData);
    public final PortfolioQueryService queries = new PortfolioQueryService(loader, marketData, lookThrough, simulation);
    public final PreTradeService preTrade = new PreTradeService(loader,
            new OrderRequestTranslator(new InstrumentResolver(marketData)), simulation, compliance,
            new OrderDraftFactory(marketData, Clock.fixed(Instant.parse("2026-10-30T09:00:00Z"), ZoneOffset.UTC), () -> "DRAFT-TEST"));
    public final MandateService mandates = new MandateService(loader, compliance);
    public final CapacityService capacity = new CapacityService(loader,
            new OrderRequestTranslator(new InstrumentResolver(marketData)), new CapacityEngine(compliance));
    public final ScenarioComparisonService scenarios = new ScenarioComparisonService(loader,
            new OrderRequestTranslator(new InstrumentResolver(marketData)), new ScenarioAnalyzer(simulation, compliance));
    public final PortfolioCatalogService catalog = new PortfolioCatalogService(marketData, marketData, marketData, marketData);
    public final PreTradeViewMapper views = new PreTradeViewMapper(marketData);
}
