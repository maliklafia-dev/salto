package com.amundi.foa.pretrade.infrastructure.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.application.copilot.AgentId;
import com.amundi.foa.pretrade.application.copilot.CapabilityCall;
import com.amundi.foa.pretrade.application.copilot.CapabilityDescriptor;
import com.amundi.foa.pretrade.application.copilot.CopilotWidget;
import com.amundi.foa.pretrade.application.InvalidRequestException;
import com.amundi.foa.pretrade.infrastructure.DemoWiring;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CopilotCapabilitiesTest {

    private final DemoWiring wiring = new DemoWiring();
    private final CopilotToolsFactory factory = new CopilotToolsFactory(wiring.queries, wiring.queries,
            wiring.preTrade, wiring.preTrade, wiring.preTrade, wiring.mandates, wiring.capacity, wiring.scenarios, wiring.views);
    private final CopilotCapabilities capabilities = new CopilotCapabilities(factory);

    @Test
    void the_mcp_server_exposes_exactly_the_same_tool_contract_as_the_tool_class() {
        List<ToolDefinition> expected = definitions(MethodToolCallbackProvider.builder()
                .toolObjects(factory.create(WidgetCollector.discarding())).build().getToolCallbacks());

        List<ToolDefinition> exposed = definitions(capabilities.mcpProvider().getToolCallbacks());

        assertThat(exposed).hasSize(8);
        assertThat(exposed).extracting(ToolDefinition::name)
                .containsExactlyElementsOf(expected.stream().map(ToolDefinition::name).toList());
        assertThat(exposed).extracting(ToolDefinition::description)
                .containsExactlyElementsOf(expected.stream().map(ToolDefinition::description).toList());
        assertThat(exposed).extracting(ToolDefinition::inputSchema)
                .containsExactlyElementsOf(expected.stream().map(ToolDefinition::inputSchema).toList());
    }

    @Test
    void the_registry_gives_the_eight_pre_trade_capabilities_to_the_compliance_agent() {
        assertThat(capabilities.registry().ownedBy(AgentId.COMPLIANCE)).extracting(CapabilityDescriptor::id)
                .containsExactlyInAnyOrder("get_portfolio_overview", "look_through_exposure", "simulate_portfolio_impact",
                        "check_pretrade_compliance", "prepare_order_draft", "find_max_compliant_size",
                        "get_mandate_cockpit", "compare_scenarios");
    }

    @Test
    void a_direct_command_runs_the_same_tool_and_returns_its_widget() {
        ToolCallbackCapabilityExecutor executor = new ToolCallbackCapabilityExecutor(capabilities);

        List<CopilotWidget> widgets = executor.execute(
                new CapabilityCall("get_mandate_cockpit", "{\"portfolioId\":\"AMUNDI-EUR-ISR\"}"), "AMUNDI-EUR-ISR");

        assertThat(widgets).extracting(CopilotWidget::type).containsExactly("cockpit");
    }

    @Test
    void a_direct_command_without_portfolio_uses_the_active_fund() {
        ToolCallbackCapabilityExecutor executor = new ToolCallbackCapabilityExecutor(capabilities);

        List<CopilotWidget> widgets = executor.execute(new CapabilityCall("get_mandate_cockpit", "{}"), "AMUNDI-EUR-CORE");

        assertThat(widgets).extracting(CopilotWidget::type).containsExactly("cockpit");
    }

    @Test
    void a_direct_command_with_malformed_arguments_is_an_invalid_request() {
        ToolCallbackCapabilityExecutor executor = new ToolCallbackCapabilityExecutor(capabilities);

        assertThatThrownBy(() -> executor.execute(new CapabilityCall("get_mandate_cockpit", "{not json"), "AMUNDI-EUR-ISR"))
                .isInstanceOf(InvalidRequestException.class);
    }

    private static List<ToolDefinition> definitions(ToolCallback[] callbacks) {
        return Arrays.stream(callbacks).map(ToolCallback::getToolDefinition).toList();
    }
}
