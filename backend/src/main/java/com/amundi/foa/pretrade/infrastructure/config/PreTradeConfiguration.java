package com.amundi.foa.pretrade.infrastructure.config;

import com.amundi.foa.pretrade.application.service.AuditTrail;
import com.amundi.foa.pretrade.application.service.CapacityService;
import com.amundi.foa.pretrade.application.service.InstrumentResolver;
import com.amundi.foa.pretrade.application.service.MandateService;
import com.amundi.foa.pretrade.application.service.PortfolioCatalogService;
import com.amundi.foa.pretrade.application.service.ScenarioComparisonService;
import com.amundi.foa.pretrade.application.service.StressTestService;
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
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires the framework-free domain and application layers. They carry no Spring annotation by design.
 */
@Configuration(proxyBeanMethods = false)
public class PreTradeConfiguration {

    @Bean
    InMemoryMarketData marketData() {
        return new InMemoryMarketData(new DemoDataset());
    }

    @Bean
    LookThroughEngine lookThroughEngine(InMemoryMarketData marketData) {
        return new LookThroughEngine(marketData);
    }

    @Bean
    SimulationEngine simulationEngine(LookThroughEngine lookThrough, InMemoryMarketData marketData) {
        return new SimulationEngine(lookThrough, marketData, SectorCorrelationRiskModel.standard());
    }

    @Bean
    ComplianceEngine complianceEngine(LookThroughEngine lookThrough, InMemoryMarketData marketData) {
        return new ComplianceEngine(lookThrough, marketData);
    }

    @Bean
    OrderDraftFactory orderDraftFactory(InMemoryMarketData marketData) {
        return new OrderDraftFactory(marketData, Clock.systemUTC(), () -> "DRAFT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
    }

    @Bean
    PreTradeContextLoader preTradeContextLoader(InMemoryMarketData marketData) {
        return new PreTradeContextLoader(marketData, marketData, marketData);
    }

    @Bean
    PortfolioQueryService portfolioQueryService(PreTradeContextLoader loader, InMemoryMarketData marketData,
                                                LookThroughEngine lookThrough, SimulationEngine simulation) {
        return new PortfolioQueryService(loader, marketData, lookThrough, simulation);
    }

    @Bean
    PreTradeService preTradeService(PreTradeContextLoader loader, InMemoryMarketData marketData, SimulationEngine simulation,
                                    ComplianceEngine compliance, OrderDraftFactory drafts,
                                    ObjectProvider<AuditTrail> audit) {
        return new PreTradeService(loader, new OrderRequestTranslator(new InstrumentResolver(marketData)), simulation,
                compliance, drafts, audit.getIfAvailable(AuditTrail::disabled));
    }

    @Bean
    MandateService mandateService(PreTradeContextLoader loader, ComplianceEngine compliance) {
        return new MandateService(loader, compliance);
    }

    @Bean
    CapacityService capacityService(PreTradeContextLoader loader, InMemoryMarketData marketData, ComplianceEngine compliance,
                                    ObjectProvider<AuditTrail> audit) {
        return new CapacityService(loader, new OrderRequestTranslator(new InstrumentResolver(marketData)),
                new CapacityEngine(compliance), audit.getIfAvailable(AuditTrail::disabled));
    }

    @Bean
    ScenarioComparisonService scenarioComparisonService(PreTradeContextLoader loader, InMemoryMarketData marketData,
                                                        SimulationEngine simulation, ComplianceEngine compliance,
                                                        ObjectProvider<AuditTrail> audit) {
        return new ScenarioComparisonService(loader, new OrderRequestTranslator(new InstrumentResolver(marketData)),
                new ScenarioAnalyzer(simulation, compliance), audit.getIfAvailable(AuditTrail::disabled));
    }

    @Bean
    PortfolioCatalogService portfolioCatalogService(InMemoryMarketData marketData) {
        return new PortfolioCatalogService(marketData, marketData, marketData, marketData);
    }

    @Bean
    StressTestService stressTestService(PreTradeContextLoader loader, InMemoryMarketData marketData,
                                      LookThroughEngine lookThrough) {
        return new StressTestService(loader, new OrderRequestTranslator(new InstrumentResolver(marketData)), lookThrough);
    }

    @Bean
    PreTradeViewMapper preTradeViewMapper(InMemoryMarketData marketData) {
        return new PreTradeViewMapper(marketData);
    }
}
