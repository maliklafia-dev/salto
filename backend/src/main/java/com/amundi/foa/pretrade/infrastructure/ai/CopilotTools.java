package com.amundi.foa.pretrade.infrastructure.ai;

import com.amundi.foa.pretrade.application.InvalidRequestException;
import com.amundi.foa.pretrade.application.NotFoundException;
import com.amundi.foa.pretrade.application.port.in.CheckPreTradeComplianceUseCase;
import com.amundi.foa.pretrade.application.port.in.LookThroughExposureQuery;
import com.amundi.foa.pretrade.application.port.in.OrderRequest;
import com.amundi.foa.pretrade.application.port.in.PortfolioOverviewQuery;
import com.amundi.foa.pretrade.application.port.in.CompareScenariosUseCase;
import com.amundi.foa.pretrade.application.port.in.FindMaxCompliantSizeUseCase;
import com.amundi.foa.pretrade.application.port.in.MandateCockpitQuery;
import com.amundi.foa.pretrade.application.port.in.PrepareOrderDraftUseCase;
import com.amundi.foa.pretrade.domain.compliance.MandateOverrides;
import com.amundi.foa.pretrade.application.port.in.SimulatePortfolioImpactUseCase;
import com.amundi.foa.pretrade.domain.model.DomainException;
import com.amundi.foa.pretrade.infrastructure.view.PreTradeViewMapper;
import com.amundi.foa.pretrade.infrastructure.view.Views.ErrorView;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

/**
 * Function-calling surface of the copilot. Every figure and verdict comes from the backend use cases; the
 * language model only chooses the tool and explains the result.
 */
public class CopilotTools {

    private static final String LIMIT_OVERRIDES_HELP = "Optional what-if changes of mandate limits by key, e.g. "
            + "{\"issuerLimit\": 12}. Keys: issuerLimit (%), carbonCeiling (% of benchmark), sectorBand (%), "
            + "largeExposureAggregate (%). For hypothetical questions only";

    private final PortfolioOverviewQuery overviewQuery;
    private final LookThroughExposureQuery exposureQuery;
    private final SimulatePortfolioImpactUseCase simulation;
    private final CheckPreTradeComplianceUseCase compliance;
    private final PrepareOrderDraftUseCase drafts;
    private final MandateCockpitQuery cockpit;
    private final FindMaxCompliantSizeUseCase capacity;
    private final CompareScenariosUseCase scenarios;
    private final PreTradeViewMapper views;
    private final WidgetCollector widgets;

    CopilotTools(PortfolioOverviewQuery overviewQuery, LookThroughExposureQuery exposureQuery,
                 SimulatePortfolioImpactUseCase simulation, CheckPreTradeComplianceUseCase compliance,
                 PrepareOrderDraftUseCase drafts, MandateCockpitQuery cockpit, FindMaxCompliantSizeUseCase capacity,
                 CompareScenariosUseCase scenarios, PreTradeViewMapper views, WidgetCollector widgets) {
        this.overviewQuery = overviewQuery;
        this.exposureQuery = exposureQuery;
        this.simulation = simulation;
        this.compliance = compliance;
        this.drafts = drafts;
        this.cockpit = cockpit;
        this.capacity = capacity;
        this.scenarios = scenarios;
        this.views = views;
        this.widgets = widgets;
    }

    /**
     * Returns the current holdings of a portfolio with weights, benchmark weights, cash, tracking error and
     * active share. Use it to answer questions about current positions or to find the exact instrument names.
     */
    @Tool(name = "get_portfolio_overview", description = """
            Current holdings of the portfolio (direct lines, funds held as single lines), market values in EUR, \
            weights and benchmark weights in percent, cash, sector breakdown after look-through, ex-ante tracking \
            error and active share versus the benchmark.""")
    public Object getPortfolioOverview(
            @ToolParam(description = "Portfolio identifier, e.g. AMUNDI-EUR-ISR") String portfolioId) {
        return call("overview", () -> views.overview(overviewQuery.overview(portfolioId)));
    }

    /**
     * Computes the real exposure of a portfolio to a country, sector, currency or issuer by looking through
     * the funds it holds. Without a value, returns the full breakdown of the dimension.
     */
    @Tool(name = "look_through_exposure", description = """
            Real exposure of the portfolio with fund look-through (ETF constituents are expanded). \
            exposureType is COUNTRY (ISO code such as FR, DE, RU), SECTOR (ENERGY, MATERIALS, INDUSTRIALS, \
            CONSUMER_DISCRETIONARY, CONSUMER_STAPLES, HEALTH_CARE, FINANCIALS, INFORMATION_TECHNOLOGY, \
            COMMUNICATION_SERVICES, UTILITIES, REAL_ESTATE), CURRENCY (EUR, GBP, CHF...) or ISSUER (company name). \
            Returns total, direct and look-through weights in percent and each contributing line with the fund it \
            comes through. Omit exposureValue to get the breakdown across all values.""")
    public Object lookThroughExposure(
            @ToolParam(description = "Portfolio identifier, e.g. AMUNDI-EUR-ISR") String portfolioId,
            @ToolParam(description = "COUNTRY, SECTOR, CURRENCY or ISSUER") String exposureType,
            @ToolParam(description = "Value to measure, e.g. ENERGY, RU, GBP, LVMH. Omit for a full breakdown", required = false)
            String exposureValue) {
        if (exposureValue == null || exposureValue.isBlank()) {
            return call("breakdown", () -> views.breakdown(portfolioId, exposureQuery.breakdown(portfolioId, exposureType)));
        }
        return call("exposure", () -> views.exposure(portfolioId, exposureQuery.exposure(portfolioId, exposureType, exposureValue)));
    }

    /**
     * Applies virtual orders to an immutable shadow copy of the portfolio and compares it with the benchmark.
     */
    @Tool(name = "simulate_portfolio_impact", description = """
            What-if simulation: applies virtual BUY/SELL orders (amounts in EUR, sells first, then buys funded by \
            cash) to a shadow copy of the portfolio, never to the real one. Returns tracking error and active share \
            before and after, cash after, and the drift (look-through weight before/after, benchmark weight, active \
            weight before/after) of the lines most affected.""")
    public Object simulatePortfolioImpact(
            @ToolParam(description = "Portfolio identifier, e.g. AMUNDI-EUR-ISR") String portfolioId,
            @ToolParam(description = "Virtual orders to simulate") List<OrderInput> proposedOrders) {
        return call("simulation", () -> views.simulation(simulation.simulate(portfolioId, requests(proposedOrders))));
    }

    /**
     * Runs the pre-trade rule engine on the shadow portfolio resulting from the proposed orders.
     */
    @Tool(name = "check_pretrade_compliance", description = """
            Pre-trade compliance check of the proposed orders against the fund mandate, evaluated on the shadow \
            portfolio with look-through. The rules depend on the fund mandate and can include normative exclusions \
            (thermal coal, controversial weapons, tobacco), Russia sanctions, a maximum weight per issuer, UCITS \
            5/10/40, a carbon intensity ceiling versus the benchmark and a sector deviation band. Returns APPROVED \
            or REJECTED and one justification per rule. Always run it before preparing an order draft.""")
    public Object checkPreTradeCompliance(
            @ToolParam(description = "Portfolio identifier, e.g. AMUNDI-EUR-ISR") String portfolioId,
            @ToolParam(description = "Virtual orders to check") List<OrderInput> proposedOrders,
            @ToolParam(description = LIMIT_OVERRIDES_HELP, required = false) Map<String, BigDecimal> limitOverrides) {
        return call("compliance", () -> views.compliance(
                compliance.check(portfolioId, requests(proposedOrders), MandateOverrides.of(limitOverrides))));
    }

    /**
     * Searches the largest size of the proposed orders that the mandate approves.
     */
    @Tool(name = "find_max_compliant_size", description = """
            Finds the largest size of the proposed reallocation that the mandate still approves, keeping the \
            proportions between the legs (sizes are rounded down to 1,000 EUR). Use it when a check is REJECTED to \
            offer the biggest compliant order, or when the manager asks how much can be bought or swapped. Returns \
            WITHIN_MANDATE (requested size passes, with the maximum), REDUCED (smaller size passes) or NONE (no size \
            passes), the scale versus the requested size, the maximal orders and the violations of the requested size.""")
    public Object findMaxCompliantSize(
            @ToolParam(description = "Portfolio identifier, e.g. AMUNDI-EUR-ISR") String portfolioId,
            @ToolParam(description = "Requested orders, whose proportions are kept") List<OrderInput> proposedOrders,
            @ToolParam(description = LIMIT_OVERRIDES_HELP, required = false) Map<String, BigDecimal> limitOverrides) {
        return call("capacity", () -> views.capacity(portfolioId,
                capacity.findMax(portfolioId, requests(proposedOrders), MandateOverrides.of(limitOverrides))));
    }

    /**
     * Puts several candidate reallocations next to the current portfolio.
     */
    @Tool(name = "compare_scenarios", description = """
            Compares up to four named what-if scenarios (each a list of virtual orders) next to the current \
            portfolio on tracking error, active share, carbon intensity, largest issuer, cash, turnover and the \
            mandate verdict with its violations. A scenario that cannot be executed is reported with its reason \
            and does not stop the others. Use it when the manager hesitates between several options.""")
    public Object compareScenarios(
            @ToolParam(description = "Portfolio identifier, e.g. AMUNDI-EUR-ISR") String portfolioId,
            @ToolParam(description = "One to four scenarios") List<ScenarioInput> scenarioInputs,
            @ToolParam(description = LIMIT_OVERRIDES_HELP, required = false) Map<String, BigDecimal> limitOverrides) {
        return call("scenarios", () -> views.comparison(portfolioId, scenarios.compare(portfolioId,
                scenarioInputs == null ? null : scenarioInputs.stream().map(ScenarioInput::toRequest).toList(),
                MandateOverrides.of(limitOverrides))));
    }

    /**
     * Shows how much of each mandate limit the portfolio consumes.
     */
    @Tool(name = "get_mandate_cockpit", description = """
            Mandate cockpit: for each measurable rule (issuer limit, carbon intensity versus the benchmark, \
            sector deviation, 5/10/40) the current value, the limit and a status OK, WATCH (at least 90% of the \
            limit) or BREACH; the issuers closest to the issuer limit with their headroom in percent and EUR; and \
            the sector deviations versus the benchmark. Use it for questions on margins, headroom or how close \
            the portfolio is to its limits.""")
    public Object getMandateCockpit(
            @ToolParam(description = "Portfolio identifier, e.g. AMUNDI-EUR-ISR") String portfolioId,
            @ToolParam(description = LIMIT_OVERRIDES_HELP, required = false) Map<String, BigDecimal> limitOverrides) {
        return call("cockpit", () -> views.cockpit(portfolioId, cockpit.cockpit(portfolioId, MandateOverrides.of(limitOverrides))));
    }

    /**
     * Builds the order draft for the dealing desk. Refused when the reallocation is not compliant.
     */
    @Tool(name = "prepare_order_draft", description = """
            Prepares an order draft (side, instrument, whole quantity, estimated amount, market or limit) for the \
            dealing desk. Only use it when the portfolio manager explicitly validated the simulation. The backend \
            re-runs the compliance check and refuses the draft if any rule fails. The draft is never sent to the \
            order management system automatically.""")
    public Object prepareOrderDraft(
            @ToolParam(description = "Portfolio identifier, e.g. AMUNDI-EUR-ISR") String portfolioId,
            @ToolParam(description = "Validated orders") List<OrderInput> proposedOrders) {
        return call("orderDraft", () -> views.draft(drafts.prepare(portfolioId, requests(proposedOrders))));
    }

    private static List<OrderRequest> requests(List<OrderInput> inputs) {
        return inputs == null ? null : inputs.stream().map(OrderInput::toRequest).toList();
    }

    private Object call(String widgetType, Supplier<Object> action) {
        try {
            Object result = action.get();
            widgets.add(widgetType, result);
            return result;
        } catch (InvalidRequestException | NotFoundException | DomainException exception) {
            ErrorView error = new ErrorView(exception.getMessage());
            widgets.add("error", error);
            return error;
        }
    }
}
