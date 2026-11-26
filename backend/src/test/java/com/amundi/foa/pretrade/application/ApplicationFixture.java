package com.amundi.foa.pretrade.application;

import static com.amundi.foa.pretrade.domain.compliance.InstrumentSpecifications.domiciledIn;
import static com.amundi.foa.pretrade.domain.compliance.InstrumentSpecifications.involvedIn;

import com.amundi.foa.pretrade.application.service.CapacityService;
import com.amundi.foa.pretrade.application.service.InstrumentResolver;
import com.amundi.foa.pretrade.application.service.MandateService;
import com.amundi.foa.pretrade.application.service.ScenarioComparisonService;
import com.amundi.foa.pretrade.domain.scenario.ScenarioAnalyzer;
import com.amundi.foa.pretrade.application.service.OrderRequestTranslator;
import com.amundi.foa.pretrade.application.service.PortfolioQueryService;
import com.amundi.foa.pretrade.application.service.PreTradeContextLoader;
import com.amundi.foa.pretrade.application.service.PreTradeService;
import com.amundi.foa.pretrade.domain.MarketFixture;
import com.amundi.foa.pretrade.domain.capacity.CapacityEngine;
import com.amundi.foa.pretrade.domain.compliance.CarbonIntensityRule;
import com.amundi.foa.pretrade.domain.compliance.ComplianceEngine;
import com.amundi.foa.pretrade.domain.compliance.ExclusionRule;
import com.amundi.foa.pretrade.domain.compliance.IssuerConcentrationRule;
import com.amundi.foa.pretrade.domain.compliance.Mandate;
import com.amundi.foa.pretrade.domain.lookthrough.LookThroughEngine;
import com.amundi.foa.pretrade.domain.model.ControversialActivity;
import com.amundi.foa.pretrade.domain.model.Weight;
import com.amundi.foa.pretrade.domain.order.OrderDraftFactory;
import com.amundi.foa.pretrade.domain.port.InstrumentCatalog;
import com.amundi.foa.pretrade.domain.simulation.SectorCorrelationRiskModel;
import com.amundi.foa.pretrade.domain.simulation.SimulationEngine;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

final class ApplicationFixture {

    static final String PORTFOLIO = MarketFixture.PORTFOLIO_ID.value();

    final InstrumentCatalog catalog = MarketFixture.catalog();
    final InstrumentResolver resolver = new InstrumentResolver(catalog);
    final OrderRequestTranslator translator = new OrderRequestTranslator(resolver);
    final LookThroughEngine lookThrough = new LookThroughEngine(catalog);
    final SimulationEngine simulation = new SimulationEngine(lookThrough, catalog, SectorCorrelationRiskModel.standard());
    final Mandate mandate = new Mandate("Test SRI mandate", List.of(
            new ExclusionRule("EXCLUSIONS", "No coal, no Russia",
                    involvedIn(ControversialActivity.THERMAL_COAL).or(domiciledIn("RU"))),
            new IssuerConcentrationRule(Weight.ofPercent("45")),
            new CarbonIntensityRule()));
    final PreTradeContextLoader loader = new PreTradeContextLoader(
            id -> id.equals(MarketFixture.PORTFOLIO_ID) ? Optional.of(MarketFixture.referencePortfolio()) : Optional.empty(),
            id -> Optional.of(MarketFixture.benchmark()),
            id -> Optional.of(mandate));
    final PortfolioQueryService queries = new PortfolioQueryService(loader, catalog, lookThrough, simulation);
    final PreTradeService preTrade = new PreTradeService(loader, translator, simulation,
            new ComplianceEngine(lookThrough, catalog),
            new OrderDraftFactory(catalog, Clock.fixed(Instant.parse("2026-10-30T09:00:00Z"), ZoneOffset.UTC), () -> "DRAFT-1"));
    final ScenarioComparisonService scenarios = new ScenarioComparisonService(loader, translator,
            new ScenarioAnalyzer(simulation, new ComplianceEngine(lookThrough, catalog)));
    final MandateService mandates = new MandateService(loader, new ComplianceEngine(lookThrough, catalog));
    final CapacityService capacity = new CapacityService(loader, translator,
            new CapacityEngine(new ComplianceEngine(lookThrough, catalog)));
}
