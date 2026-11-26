package com.amundi.foa.pretrade.infrastructure.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.infrastructure.DemoWiring;
import com.amundi.foa.pretrade.infrastructure.view.Views.BreakdownView;
import com.amundi.foa.pretrade.infrastructure.view.Views.CapacityView;
import com.amundi.foa.pretrade.infrastructure.view.Views.CockpitView;
import com.amundi.foa.pretrade.infrastructure.view.Views.ComplianceView;
import com.amundi.foa.pretrade.infrastructure.view.Views.ScenarioComparisonView;
import com.amundi.foa.pretrade.infrastructure.view.Views.ScenarioView;
import com.amundi.foa.pretrade.infrastructure.view.Views.ErrorView;
import com.amundi.foa.pretrade.infrastructure.view.Views.ExposureView;
import com.amundi.foa.pretrade.infrastructure.view.Views.OrderDraftView;
import com.amundi.foa.pretrade.infrastructure.view.Views.SimulationView;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.annotation.Tool;

class CopilotToolsTest {

    private static final String ISR = "AMUNDI-EUR-ISR";

    private final DemoWiring wiring = new DemoWiring();
    private final CopilotToolsFactory factory = new CopilotToolsFactory(wiring.queries, wiring.queries,
            wiring.preTrade, wiring.preTrade, wiring.preTrade, wiring.mandates, wiring.capacity, wiring.scenarios, wiring.views);
    private final WidgetCollector widgets = WidgetCollector.recording();
    private final CopilotTools tools = factory.create(widgets);

    private static List<OrderInput> swap(String millions) {
        BigDecimal amount = new BigDecimal(millions).movePointRight(6);
        return List.of(new OrderInput("SELL", "TotalEnergies", amount, null), new OrderInput("BUY", "ASML", amount, null));
    }

    @Test
    void the_eight_tools_are_exposed_with_their_contract_names() {
        List<String> names = Arrays.stream(CopilotTools.class.getMethods())
                .filter(method -> method.isAnnotationPresent(Tool.class))
                .map(method -> method.getAnnotation(Tool.class).name())
                .toList();

        assertThat(names).containsExactlyInAnyOrder("get_portfolio_overview", "look_through_exposure",
                "simulate_portfolio_impact", "check_pretrade_compliance", "prepare_order_draft",
                "find_max_compliant_size", "get_mandate_cockpit", "compare_scenarios");
        assertThat(Arrays.stream(CopilotTools.class.getMethods()).filter(m -> m.isAnnotationPresent(Tool.class)))
                .allSatisfy(method -> assertThat(method.getAnnotation(Tool.class).description()).hasSizeGreaterThan(80));
    }

    @Test
    void each_tool_result_is_recorded_as_a_widget_for_the_ui() {
        Object exposure = tools.lookThroughExposure(ISR, "SECTOR", "ENERGY");
        Object breakdown = tools.lookThroughExposure(ISR, "COUNTRY", null);
        Object simulation = tools.simulatePortfolioImpact(ISR, swap("2"));
        Object compliance = tools.checkPreTradeCompliance(ISR, swap("2"), null);
        Object draft = tools.prepareOrderDraft(ISR, swap("2"));
        Object capacity = tools.findMaxCompliantSize(ISR, swap("5"), null);
        Object cockpit = tools.getMandateCockpit(ISR, null);
        Object comparison = tools.compareScenarios(ISR, List.of(new ScenarioInput("Swap 2M", swap("2")),
                new ScenarioInput("Swap 5M", swap("5"))), null);

        assertThat(exposure).isInstanceOf(ExposureView.class);
        assertThat(breakdown).isInstanceOf(BreakdownView.class);
        assertThat(simulation).isInstanceOf(SimulationView.class);
        assertThat(((ComplianceView) compliance).status()).isEqualTo("APPROVED");
        assertThat(((OrderDraftView) draft).lines()).hasSize(2);
        assertThat(((CapacityView) capacity).status()).isEqualTo("REDUCED");
        assertThat(((CockpitView) cockpit).gauges()).isNotEmpty();
        assertThat(widgets.widgets()).extracting(Widget::type)
                .containsExactly("exposure", "breakdown", "simulation", "compliance", "orderDraft", "capacity", "cockpit", "scenarios");
        ScenarioComparisonView scenarios = (ScenarioComparisonView) comparison;
        assertThat(scenarios.scenarios()).extracting(ScenarioView::status).containsExactly("APPROVED", "REJECTED");
    }

    @Test
    void business_errors_are_returned_to_the_model_as_messages_instead_of_exceptions() {
        Object rejectedDraft = tools.prepareOrderDraft(ISR, swap("5"));
        Object badType = tools.lookThroughExposure(ISR, "RATING", "AAA");
        Object noOrders = tools.simulatePortfolioImpact(ISR, null);

        assertThat(rejectedDraft).isInstanceOf(ErrorView.class);
        assertThat(((ErrorView) rejectedDraft).error()).contains("ISSUER_CONCENTRATION");
        assertThat(badType).isInstanceOf(ErrorView.class);
        assertThat(noOrders).isInstanceOf(ErrorView.class);
        assertThat(widgets.widgets()).extracting(Widget::type).containsOnly("error");
    }

    @Test
    void a_discarding_collector_keeps_nothing_for_mcp_clients() {
        WidgetCollector discarding = WidgetCollector.discarding();
        CopilotTools mcpTools = factory.create(discarding);

        Object result = mcpTools.lookThroughExposure(ISR, "SECTOR", "ENERGY");

        assertThat(result).isInstanceOf(ExposureView.class);
        assertThat(discarding.widgets()).isEmpty();
    }
}
