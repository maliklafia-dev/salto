package com.amundi.foa.pretrade.application.copilot;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class CopilotOrchestratorFailureTest {

    private final CapabilityRegistry registry = new CapabilityRegistry(List.of(
            new CapabilityDescriptor("get_mandate_cockpit", AgentId.COMPLIANCE, "Mandate gauges")));

    @Test
    void a_model_failing_mid_request_keeps_the_widgets_and_the_counts_already_gathered() {
        AgentRun failedRun = new AgentRun("", List.of(new CopilotWidget("cockpit", "gauges")), List.of("get_mandate_cockpit"), 2,
                new TokenUsage(500L, 10L), RequestOutcome.UNAVAILABLE);
        CopilotOrchestrator orchestrator = new CopilotOrchestrator(registry, (call, fund) -> List.of(),
                runtime(failedRun), Budget.DEFAULT, () -> 0L);

        CopilotReply reply = orchestrator.handle(CopilotRequest.freeText("conv-1", "Cockpit?", "AMUNDI-EUR-ISR"));

        assertThat(reply.reply()).isEqualTo(CopilotOrchestrator.UNAVAILABLE);
        assertThat(reply.widgets()).extracting(CopilotWidget::type).containsExactly("cockpit");
        assertThat(reply.trace().modelCalls()).isEqualTo(2);
        assertThat(reply.trace().capabilitiesCalled()).containsExactly("get_mandate_cockpit");
        assertThat(reply.trace().outcome()).isEqualTo(RequestOutcome.UNAVAILABLE);
    }

    @Test
    void an_unexpected_capability_fault_is_reported_as_unavailable_not_as_a_bad_request() {
        CopilotOrchestrator orchestrator = new CopilotOrchestrator(registry, (call, fund) -> {
            throw new IllegalStateException("database down");
        }, runtime(null), Budget.DEFAULT, () -> 0L);

        CopilotReply reply = orchestrator.handle(new CopilotRequest("conv-2", "Cockpit", "AMUNDI-EUR-ISR",
                new CapabilityCall("get_mandate_cockpit", "{}")));

        assertThat(reply.reply()).isEqualTo(CopilotOrchestrator.CAPABILITY_FAILED).doesNotContain("database");
        assertThat(reply.trace().outcome()).isEqualTo(RequestOutcome.UNAVAILABLE);
    }

    private static AgentRuntime runtime(AgentRun run) {
        return new AgentRuntime() {
            @Override
            public boolean isAvailable() {
                return true;
            }

            @Override
            public AgentRun run(AgentSpec agent, AgentTask task, Budget budget) {
                return run;
            }
        };
    }
}
