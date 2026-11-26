package com.amundi.foa.pretrade.infrastructure.web;

import com.amundi.foa.pretrade.application.port.in.CheckPreTradeComplianceUseCase;
import com.amundi.foa.pretrade.application.port.in.LookThroughExposureQuery;
import com.amundi.foa.pretrade.application.port.in.PortfolioOverviewQuery;
import com.amundi.foa.pretrade.application.port.in.CompareScenariosUseCase;
import com.amundi.foa.pretrade.application.port.in.FindMaxCompliantSizeUseCase;
import com.amundi.foa.pretrade.infrastructure.view.Views.ScenarioComparisonView;
import com.amundi.foa.pretrade.application.port.in.MandateCockpitQuery;
import com.amundi.foa.pretrade.application.port.in.MandateQuery;
import com.amundi.foa.pretrade.application.port.in.PrepareOrderDraftUseCase;
import com.amundi.foa.pretrade.domain.compliance.MandateOverrides;
import com.amundi.foa.pretrade.infrastructure.view.Views.CapacityView;
import com.amundi.foa.pretrade.infrastructure.view.Views.CockpitView;
import com.amundi.foa.pretrade.infrastructure.view.Views.MandateView;
import com.amundi.foa.pretrade.application.port.in.SimulatePortfolioImpactUseCase;
import com.amundi.foa.pretrade.infrastructure.view.PreTradeViewMapper;
import com.amundi.foa.pretrade.infrastructure.view.Views.ComplianceView;
import com.amundi.foa.pretrade.infrastructure.view.Views.OrderDraftView;
import com.amundi.foa.pretrade.infrastructure.view.Views.PortfolioOverviewView;
import com.amundi.foa.pretrade.infrastructure.view.Views.SimulationView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Direct HTTP access to the pre-trade use cases, used by the UI quick actions and by integration clients.
 */
@RestController
@RequestMapping("/api/portfolios/{portfolioId}")
public class PortfolioController {

    private final PortfolioOverviewQuery overviewQuery;
    private final LookThroughExposureQuery exposureQuery;
    private final SimulatePortfolioImpactUseCase simulation;
    private final CheckPreTradeComplianceUseCase compliance;
    private final PrepareOrderDraftUseCase drafts;
    private final MandateQuery mandateQuery;
    private final MandateCockpitQuery cockpitQuery;
    private final FindMaxCompliantSizeUseCase capacity;
    private final CompareScenariosUseCase scenarios;
    private final PreTradeViewMapper views;

    public PortfolioController(PortfolioOverviewQuery overviewQuery, LookThroughExposureQuery exposureQuery,
                               SimulatePortfolioImpactUseCase simulation, CheckPreTradeComplianceUseCase compliance,
                               PrepareOrderDraftUseCase drafts, MandateQuery mandateQuery,
                               MandateCockpitQuery cockpitQuery, FindMaxCompliantSizeUseCase capacity,
                               CompareScenariosUseCase scenarios, PreTradeViewMapper views) {
        this.overviewQuery = overviewQuery;
        this.exposureQuery = exposureQuery;
        this.simulation = simulation;
        this.compliance = compliance;
        this.drafts = drafts;
        this.mandateQuery = mandateQuery;
        this.cockpitQuery = cockpitQuery;
        this.capacity = capacity;
        this.scenarios = scenarios;
        this.views = views;
    }

    @GetMapping("/overview")
    public PortfolioOverviewView overview(@PathVariable String portfolioId) {
        return views.overview(overviewQuery.overview(portfolioId));
    }

    @GetMapping("/exposure")
    public Object exposure(@PathVariable String portfolioId, @RequestParam String type,
                           @RequestParam(required = false) String value) {
        if (value == null || value.isBlank()) {
            return views.breakdown(portfolioId, exposureQuery.breakdown(portfolioId, type));
        }
        return views.exposure(portfolioId, exposureQuery.exposure(portfolioId, type, value));
    }

    @PostMapping("/simulation")
    public SimulationView simulate(@PathVariable String portfolioId, @RequestBody OrdersRequest request) {
        return views.simulation(simulation.simulate(portfolioId, request.orders()));
    }

    @PostMapping("/compliance-check")
    public ComplianceView check(@PathVariable String portfolioId, @RequestBody OrdersRequest request) {
        return views.compliance(compliance.check(portfolioId, request.orders(), request.mandateOverrides()));
    }

    @PostMapping("/order-drafts")
    public OrderDraftView draft(@PathVariable String portfolioId, @RequestBody OrdersRequest request) {
        return views.draft(drafts.prepare(portfolioId, request.orders()));
    }

    @GetMapping("/mandate")
    public MandateView mandate(@PathVariable String portfolioId) {
        return views.mandate(portfolioId, mandateQuery.describe(portfolioId));
    }

    @GetMapping("/cockpit")
    public CockpitView cockpit(@PathVariable String portfolioId) {
        return views.cockpit(portfolioId, cockpitQuery.cockpit(portfolioId, MandateOverrides.none()));
    }

    @PostMapping("/cockpit")
    public CockpitView sandboxCockpit(@PathVariable String portfolioId, @RequestBody OverridesRequest request) {
        return views.cockpit(portfolioId, cockpitQuery.cockpit(portfolioId, MandateOverrides.of(request.overrides())));
    }

    @PostMapping("/capacity")
    public CapacityView capacity(@PathVariable String portfolioId, @RequestBody OrdersRequest request) {
        return views.capacity(portfolioId, capacity.findMax(portfolioId, request.orders(), request.mandateOverrides()));
    }

    @PostMapping("/scenarios")
    public ScenarioComparisonView scenarios(@PathVariable String portfolioId, @RequestBody ScenariosRequest request) {
        return views.comparison(portfolioId, scenarios.compare(portfolioId, request.scenarios(), request.mandateOverrides()));
    }
}
