package com.amundi.foa.pretrade.infrastructure.view;

import com.amundi.foa.pretrade.application.port.in.MandateDescription;
import com.amundi.foa.pretrade.application.port.in.ScenarioComparison;
import com.amundi.foa.pretrade.domain.scenario.ScenarioMetrics;
import com.amundi.foa.pretrade.domain.scenario.ScenarioOutcome;
import com.amundi.foa.pretrade.infrastructure.view.Views.ScenarioComparisonView;
import com.amundi.foa.pretrade.infrastructure.view.Views.ScenarioView;
import com.amundi.foa.pretrade.application.port.in.PortfolioSummary;
import com.amundi.foa.pretrade.domain.model.Instrument;
import com.amundi.foa.pretrade.infrastructure.view.Views.InstrumentView;
import com.amundi.foa.pretrade.infrastructure.view.Views.PortfolioSummaryView;
import com.amundi.foa.pretrade.domain.capacity.CapacityResult;
import com.amundi.foa.pretrade.domain.compliance.MandateCockpit;
import com.amundi.foa.pretrade.domain.compliance.RuleParameter;
import com.amundi.foa.pretrade.infrastructure.view.Views.CapacityView;
import com.amundi.foa.pretrade.infrastructure.view.Views.CockpitView;
import com.amundi.foa.pretrade.infrastructure.view.Views.GaugeView;
import com.amundi.foa.pretrade.infrastructure.view.Views.IssuerHeadroomView;
import com.amundi.foa.pretrade.infrastructure.view.Views.MandateRuleView;
import com.amundi.foa.pretrade.infrastructure.view.Views.MandateView;
import com.amundi.foa.pretrade.infrastructure.view.Views.ParameterView;
import com.amundi.foa.pretrade.infrastructure.view.Views.SectorDeviationView;
import com.amundi.foa.pretrade.application.port.in.ExposureBreakdown;
import com.amundi.foa.pretrade.application.port.in.PortfolioOverview;
import com.amundi.foa.pretrade.domain.compliance.ComplianceReport;
import com.amundi.foa.pretrade.domain.lookthrough.ExposureReport;
import com.amundi.foa.pretrade.domain.lookthrough.LookThroughLine;
import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.model.Portfolio;
import com.amundi.foa.pretrade.domain.model.ProposedOrder;
import com.amundi.foa.pretrade.domain.model.Weight;
import com.amundi.foa.pretrade.domain.order.DraftLine;
import com.amundi.foa.pretrade.domain.order.OrderDraft;
import com.amundi.foa.pretrade.domain.port.InstrumentCatalog;
import com.amundi.foa.pretrade.domain.simulation.DriftLine;
import com.amundi.foa.pretrade.domain.simulation.SimulationResult;
import com.amundi.foa.pretrade.infrastructure.view.Views.BreakdownView;
import com.amundi.foa.pretrade.infrastructure.view.Views.ComplianceView;
import com.amundi.foa.pretrade.infrastructure.view.Views.ContributionView;
import com.amundi.foa.pretrade.infrastructure.view.Views.DraftLineView;
import com.amundi.foa.pretrade.infrastructure.view.Views.DriftView;
import com.amundi.foa.pretrade.infrastructure.view.Views.ExposureView;
import com.amundi.foa.pretrade.infrastructure.view.Views.HoldingView;
import com.amundi.foa.pretrade.infrastructure.view.Views.OrderDraftView;
import com.amundi.foa.pretrade.infrastructure.view.Views.OrderView;
import com.amundi.foa.pretrade.infrastructure.view.Views.PortfolioOverviewView;
import com.amundi.foa.pretrade.infrastructure.view.Views.RuleView;
import com.amundi.foa.pretrade.infrastructure.view.Views.SimulationView;
import com.amundi.foa.pretrade.infrastructure.view.Views.WeightView;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

public class PreTradeViewMapper {

    public static final String DEALING_DESK = "DEALING_DESK";
    static final int MAX_DRIFT_LINES = 10;
    private static final String DIRECT = "Direct";

    private final InstrumentCatalog catalog;

    public PreTradeViewMapper(InstrumentCatalog catalog) {
        this.catalog = catalog;
    }

    public PortfolioOverviewView overview(PortfolioOverview overview) {
        Portfolio portfolio = overview.portfolio();
        List<HoldingView> holdings = overview.holdings().stream()
                .map(h -> new HoldingView(h.instrument().id().value(), h.instrument().name(), h.instrument().type().name(),
                        h.instrument().sector().name(), h.instrument().country(), amount(h.marketValue()),
                        h.weight().percent(), h.benchmarkWeight().percent()))
                .toList();
        return new PortfolioOverviewView(portfolio.id().value(), portfolio.name(), overview.benchmark().name(),
                overview.mandate(), amount(portfolio.totalValue()), amount(portfolio.cash()),
                portfolio.cashWeight().percent(), overview.riskMetrics().trackingErrorPercent(),
                overview.riskMetrics().activeSharePercent(), holdings, weights(overview.sectorBreakdown()),
                weights(overview.benchmarkSectorBreakdown()));
    }

    public PortfolioSummaryView summary(PortfolioSummary summary) {
        return new PortfolioSummaryView(summary.id(), summary.name(), summary.benchmark(), summary.mandate(),
                amount(summary.totalAssets()));
    }

    public InstrumentView instrument(Instrument instrument) {
        return new InstrumentView(instrument.id().value(), instrument.name(), instrument.issuer(), instrument.type().name(),
                instrument.sector().name(), instrument.country());
    }

    public ExposureView exposure(String portfolioId, ExposureReport report) {
        List<ContributionView> contributions = report.contributions().stream().map(this::contribution).toList();
        return new ExposureView(portfolioId, report.type().name(), report.value(), report.total().percent(),
                report.direct().percent(), report.lookThrough().percent(), contributions);
    }

    public BreakdownView breakdown(String portfolioId, ExposureBreakdown breakdown) {
        return new BreakdownView(portfolioId, breakdown.type().name(), weights(breakdown.weights()));
    }

    public SimulationView simulation(SimulationResult result) {
        List<DriftView> drift = result.drift().stream()
                .sorted(Comparator.comparing((DriftLine line) -> !line.isAffected())
                        .thenComparing(line -> line.activeAfter().abs(), Comparator.reverseOrder()))
                .limit(MAX_DRIFT_LINES)
                .map(line -> new DriftView(line.instrument().id().value(), line.instrument().name(),
                        line.portfolioBefore().percent(), line.portfolioAfter().percent(), line.benchmark().percent(),
                        line.activeBefore().percent(), line.activeAfter().percent()))
                .toList();
        return new SimulationView(result.current().id().value(), result.benchmark().name(), orders(result.orders()),
                result.before().trackingErrorPercent(), result.after().trackingErrorPercent(),
                result.before().activeSharePercent(), result.after().activeSharePercent(),
                amount(result.shadow().cash()), drift);
    }

    public ComplianceView compliance(ComplianceReport report) {
        List<RuleView> rules = report.results().stream()
                .map(r -> new RuleView(r.code(), r.description(), r.passed(), r.justification()))
                .toList();
        return new ComplianceView(report.portfolioId().value(), report.mandate(), report.status().name(), rules);
    }

    public OrderDraftView draft(OrderDraft draft) {
        List<DraftLineView> lines = draft.lines().stream().map(PreTradeViewMapper::draftLine).toList();
        return new OrderDraftView(draft.draftId(), draft.portfolioId().value(), draft.createdAt(), draft.status(),
                DEALING_DESK, lines);
    }

    public MandateView mandate(String portfolioId, MandateDescription description) {
        List<MandateRuleView> rules = description.rules().stream()
                .map(rule -> new MandateRuleView(rule.code(), rule.description(),
                        rule.parameters().stream().map(PreTradeViewMapper::parameter).toList()))
                .toList();
        return new MandateView(portfolioId, description.name(), rules);
    }

    public CockpitView cockpit(String portfolioId, MandateCockpit cockpit) {
        List<GaugeView> gauges = cockpit.gauges().stream()
                .map(g -> new GaugeView(g.code(), g.label(), g.current(), g.limit(), g.unit(), g.status().name()))
                .toList();
        List<IssuerHeadroomView> issuers = cockpit.issuers().stream()
                .map(i -> new IssuerHeadroomView(i.issuer(), i.weight().percent(), i.limit().percent(),
                        i.headroom().percent(), amount(i.headroomAmount())))
                .toList();
        List<SectorDeviationView> sectors = cockpit.sectors().stream()
                .map(d -> new SectorDeviationView(d.sector().name(), d.portfolio().percent(), d.benchmark().percent(),
                        d.active().percent()))
                .toList();
        return new CockpitView(portfolioId, cockpit.mandate(), amount(cockpit.totalAssets()), gauges, issuers, sectors,
                cockpit.sectorBand() == null ? null : cockpit.sectorBand().percent());
    }

    public CapacityView capacity(String portfolioId, CapacityResult result) {
        List<RuleView> violations = result.requestedReport().map(ComplianceReport::violations).orElse(List.of()).stream()
                .map(r -> new RuleView(r.code(), r.description(), r.passed(), r.justification()))
                .toList();
        String requestedStatus = result.requestedReport().map(report -> report.status().name()).orElse(null);
        return new CapacityView(portfolioId, result.status().name(), result.scalePercent(), requestedStatus, violations,
                orders(result.requested()), orders(result.maximalOrders()), result.evaluations());
    }

    public ScenarioComparisonView comparison(String portfolioId, ScenarioComparison comparison) {
        return new ScenarioComparisonView(portfolioId, comparison.mandate(), scenario(comparison.baseline()),
                comparison.scenarios().stream().map(this::scenario).toList());
    }

    private ScenarioView scenario(ScenarioOutcome outcome) {
        if (outcome.isFailure()) {
            return new ScenarioView(outcome.name(), orders(outcome.orders()), outcome.failure(), null, List.of(),
                    null, null, null, null, null, null, null);
        }
        ScenarioMetrics metrics = outcome.metrics();
        List<RuleView> violations = outcome.report().violations().stream()
                .map(r -> new RuleView(r.code(), r.description(), r.passed(), r.justification()))
                .toList();
        return new ScenarioView(outcome.name(), orders(outcome.orders()), null, outcome.report().status().name(), violations,
                metrics.trackingErrorPercent(), metrics.activeSharePercent(), metrics.carbonIntensity(),
                metrics.largestIssuer(), metrics.largestIssuerWeight().percent(), metrics.cashWeight().percent(),
                metrics.turnoverPercent());
    }

    private static ParameterView parameter(RuleParameter parameter) {
        return new ParameterView(parameter.key(), parameter.label(), parameter.value(), parameter.min(), parameter.max(),
                parameter.step(), parameter.unit());
    }

    private List<OrderView> orders(List<ProposedOrder> orders) {
        return orders.stream()
                .map(order -> new OrderView(order.side().name(), order.instrumentId().value(),
                        catalog.get(order.instrumentId()).name(), amount(order.amount()),
                        order.limit().map(PreTradeViewMapper::amount).orElse(null)))
                .toList();
    }

    private ContributionView contribution(LookThroughLine line) {
        return new ContributionView(line.instrument().id().value(), line.instrument().name(), line.weight().percent(),
                line.fund().map(fund -> fund.name()).orElse(DIRECT));
    }

    private static DraftLineView draftLine(DraftLine line) {
        return new DraftLineView(line.side().name(), line.instrumentId().value(), line.instrumentName(), line.quantity(),
                line.limitPrice() == null ? "MARKET" : "LIMIT", amount(line.referencePrice()),
                amount(line.estimatedAmount()), line.limitPrice() == null ? null : amount(line.limitPrice()));
    }

    private static List<WeightView> weights(Map<String, Weight> weights) {
        return weights.entrySet().stream().map(e -> new WeightView(e.getKey(), e.getValue().percent())).toList();
    }

    private static BigDecimal amount(Money money) {
        return money.amount();
    }
}
