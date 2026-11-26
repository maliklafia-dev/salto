package com.amundi.foa.pretrade.infrastructure.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.application.copilot.CapabilityCall;
import com.amundi.foa.pretrade.application.copilot.CopilotWidget;
import com.amundi.foa.pretrade.infrastructure.DemoWiring;
import com.amundi.foa.pretrade.infrastructure.view.Views.CockpitView;
import java.util.List;
import org.junit.jupiter.api.Test;

class ToolCallbackCapabilityExecutorTest {

    private final DemoWiring wiring = new DemoWiring();
    private final ToolCallbackCapabilityExecutor executor = new ToolCallbackCapabilityExecutor(new CopilotCapabilities(
            new CopilotToolsFactory(wiring.queries, wiring.queries, wiring.preTrade, wiring.preTrade, wiring.preTrade,
                    wiring.mandates, wiring.capacity, wiring.scenarios, wiring.views)));

    @Test
    void a_fund_named_in_the_arguments_never_replaces_the_validated_fund() {
        List<CopilotWidget> widgets = executor.execute(
                new CapabilityCall("get_mandate_cockpit", "{\"portfolioId\":\"AMUNDI-WLD-CLIMATE\"}"), "AMUNDI-EUR-ISR");

        assertThat(widgets).singleElement().satisfies(widget ->
                assertThat(((CockpitView) widget.data()).portfolioId()).isEqualTo("AMUNDI-EUR-ISR"));
    }
}
