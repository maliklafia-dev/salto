package com.amundi.foa.pretrade.infrastructure.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.application.copilot.AgentId;
import com.amundi.foa.pretrade.application.copilot.CapabilityCall;
import com.amundi.foa.pretrade.application.copilot.CapabilityDescriptor;
import com.amundi.foa.pretrade.application.copilot.CopilotWidget;
import com.amundi.foa.pretrade.application.port.in.RiskLensReport;
import com.amundi.foa.pretrade.application.port.in.RiskLensQuery;
import com.amundi.foa.pretrade.infrastructure.DemoWiring;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;

class RiskToolsTest {

    private static final RiskLensReport REPORT = new RiskLensReport("AMUNDI-EUR-ISR", RiskLensReport.Status.INSUFFICIENT_DATA,
            12, null, null, List.of(), List.of());

    private final DemoWiring wiring = new DemoWiring();
    private final RiskLensQuery riskLens = (portfolioId, orders) -> REPORT;
    private final CopilotCapabilities capabilities = new CopilotCapabilities(List.of(
            ToolSet.compliance(new CopilotToolsFactory(wiring.queries, wiring.queries, wiring.preTrade, wiring.preTrade,
                    wiring.preTrade, wiring.mandates, wiring.capacity, wiring.scenarios, wiring.views)),
            RiskTools.toolSet(riskLens)));

    @Test
    void the_risk_lens_is_owned_by_the_quantitative_risk_agent_and_compliance_keeps_its_eight_tools() {
        assertThat(capabilities.registry().ownedBy(AgentId.QUANT_RISK)).extracting(CapabilityDescriptor::id)
                .containsExactly("get_risk_lens");
        assertThat(capabilities.registry().ownedBy(AgentId.COMPLIANCE)).hasSize(8);
    }

    @Test
    void the_same_report_comes_back_as_a_direct_command_and_over_mcp() {
        List<CopilotWidget> widgets = new ToolCallbackCapabilityExecutor(capabilities)
                .execute(new CapabilityCall("get_risk_lens", "{}"), "AMUNDI-EUR-ISR");

        assertThat(widgets).singleElement().satisfies(widget -> {
            assertThat(widget.type()).isEqualTo("riskLens");
            assertThat(widget.data()).isEqualTo(REPORT);
        });
        assertThat(Arrays.stream(capabilities.mcpProvider().getToolCallbacks()).map(ToolCallback::getToolDefinition)
                .map(definition -> definition.name())).contains("get_risk_lens");
    }
}
