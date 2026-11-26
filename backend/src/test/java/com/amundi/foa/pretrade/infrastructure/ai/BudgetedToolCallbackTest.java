package com.amundi.foa.pretrade.infrastructure.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

class BudgetedToolCallbackTest {

    @Test
    void tool_calls_beyond_the_budget_stop_the_agent_without_reaching_the_tool() {
        RecordingTool tool = new RecordingTool();
        AgentBudgetMeter meter = new AgentBudgetMeter(2, 4);
        BudgetedToolCallback budgeted = new BudgetedToolCallback(tool, meter);

        budgeted.call("{}");
        budgeted.call("{}");

        assertThatThrownBy(() -> budgeted.call("{}")).isInstanceOf(BudgetExhaustedException.class);
        assertThat(tool.inputs).hasSize(2);
        assertThat(meter.capabilitiesCalled()).containsExactly("get_mandate_cockpit", "get_mandate_cockpit");
    }

    @Test
    void model_calls_beyond_the_budget_are_refused() {
        AgentBudgetMeter meter = new AgentBudgetMeter(8, 2);

        meter.beforeModelCall();
        meter.beforeModelCall();

        assertThatThrownBy(meter::beforeModelCall).isInstanceOf(BudgetExhaustedException.class);
        assertThat(meter.modelCalls()).isEqualTo(2);
    }

    @Test
    void the_budgeted_tool_keeps_the_contract_of_the_wrapped_tool() {
        RecordingTool tool = new RecordingTool();

        assertThat(new BudgetedToolCallback(tool, new AgentBudgetMeter(1, 1)).getToolDefinition())
                .isSameAs(tool.getToolDefinition());
    }

    private static final class RecordingTool implements ToolCallback {
        final List<String> inputs = new ArrayList<>();
        private final ToolDefinition definition = ToolDefinition.builder()
                .name("get_mandate_cockpit").description("Mandate gauges").inputSchema("{}").build();

        @Override
        public ToolDefinition getToolDefinition() {
            return definition;
        }

        @Override
        public String call(String toolInput) {
            inputs.add(toolInput);
            return "{}";
        }
    }
}
