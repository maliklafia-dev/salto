package com.amundi.foa.pretrade.infrastructure.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.application.copilot.AgentRun;
import com.amundi.foa.pretrade.application.copilot.AgentRuntime;
import com.amundi.foa.pretrade.application.copilot.AgentSpec;
import com.amundi.foa.pretrade.application.copilot.AgentTask;
import com.amundi.foa.pretrade.application.copilot.Budget;
import com.amundi.foa.pretrade.application.copilot.CapabilityRegistry;
import com.amundi.foa.pretrade.application.copilot.CopilotOrchestrator;
import com.amundi.foa.pretrade.application.copilot.CopilotRequest;
import com.amundi.foa.pretrade.application.copilot.RequestOutcome;
import com.amundi.foa.pretrade.application.copilot.TokenUsage;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;

class ChatAnswerJsonTest {

    private static final String MARKER = "Confidential-plan-42";
    private static final String FAKE_KEY = "confidential-test-sentinel";

    @Test
    void the_serialised_trace_contains_neither_the_message_nor_a_key() throws Exception {
        AgentRuntime runtime = new AgentRuntime() {
            @Override
            public boolean isAvailable() {
                return true;
            }

            @Override
            public AgentRun run(AgentSpec agent, AgentTask task, Budget budget) {
                return new AgentRun("done", List.of(), List.of("get_mandate_cockpit"), 1, new TokenUsage(10L, 2L),
                        RequestOutcome.COMPLETED);
            }
        };
        CopilotOrchestrator orchestrator = new CopilotOrchestrator(new CapabilityRegistry(List.of()), (call, fund) -> List.of(),
                runtime, Budget.DEFAULT, () -> 0L);

        ChatAnswer answer = ChatAnswer.of(orchestrator.handle(
                CopilotRequest.freeText("conv-1", MARKER + " with " + FAKE_KEY, "AMUNDI-EUR-ISR")));
        String trace = new ObjectMapper().writeValueAsString(answer.trace());

        assertThat(trace).contains("\"route\":\"AGENT\"", "\"modelCalls\":1").doesNotContain(MARKER, FAKE_KEY);
    }
}
