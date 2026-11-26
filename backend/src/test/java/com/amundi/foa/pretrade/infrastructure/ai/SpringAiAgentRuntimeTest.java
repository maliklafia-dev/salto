package com.amundi.foa.pretrade.infrastructure.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.application.copilot.AgentId;
import com.amundi.foa.pretrade.application.copilot.AgentRun;
import com.amundi.foa.pretrade.application.copilot.AgentSpec;
import com.amundi.foa.pretrade.application.copilot.AgentTask;
import com.amundi.foa.pretrade.application.copilot.Budget;
import com.amundi.foa.pretrade.application.copilot.CapabilityDescriptor;
import com.amundi.foa.pretrade.application.copilot.CopilotWidget;
import com.amundi.foa.pretrade.application.copilot.RequestOutcome;
import com.amundi.foa.pretrade.application.copilot.TokenUsage;
import com.amundi.foa.pretrade.infrastructure.DemoWiring;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.tool.ToolCallback;

class SpringAiAgentRuntimeTest {

    private static final String COCKPIT_CALL = "{\"portfolioId\":\"AMUNDI-EUR-ISR\"}";

    private final DemoWiring wiring = new DemoWiring();
    private final CopilotCapabilities capabilities = new CopilotCapabilities(new CopilotToolsFactory(wiring.queries,
            wiring.queries, wiring.preTrade, wiring.preTrade, wiring.preTrade, wiring.mandates, wiring.capacity,
            wiring.scenarios, wiring.views));
    private final ChatMemory memory = MessageWindowChatMemory.builder().maxMessages(30).build();
    private final AgentSpec compliance = new AgentSpec(AgentId.COMPLIANCE, capabilities.registry().ownedBy(AgentId.COMPLIANCE));

    private SpringAiAgentRuntime runtime(ChatModel model) {
        return new SpringAiAgentRuntime(model, DefaultToolCallingManager.builder().build(), memory, capabilities,
                Map.of(AgentId.COMPLIANCE, "You are the compliance agent."), true);
    }

    @Test
    void a_tool_call_then_an_answer_completes_with_widgets_counts_tokens_and_memory() {
        ScriptedModel model = new ScriptedModel(List.of(
                prompt -> toolCall("get_mandate_cockpit", COCKPIT_CALL, 300, 20),
                prompt -> text("The largest issuer is at 8.81%.", 400, 30)));

        AgentRun run = runtime(model).run(compliance, new AgentTask("conv-1", "Cockpit?", "AMUNDI-EUR-ISR"), Budget.DEFAULT);

        assertThat(run.outcome()).isEqualTo(RequestOutcome.COMPLETED);
        assertThat(run.reply()).isEqualTo("The largest issuer is at 8.81%.");
        assertThat(run.widgets()).extracting(CopilotWidget::type).containsExactly("cockpit");
        assertThat(run.capabilitiesCalled()).containsExactly("get_mandate_cockpit");
        assertThat(run.modelCalls()).isEqualTo(2);
        assertThat(run.tokens()).isEqualTo(new TokenUsage(700L, 50L));
        assertThat(memory.get("conv-1")).extracting(Message::getText)
                .containsExactly("[Active portfolio: AMUNDI-EUR-ISR]\nCockpit?", "The largest issuer is at 8.81%.");
    }

    @Test
    void the_agent_is_only_given_the_tools_of_its_own_capabilities() {
        ScriptedModel model = new ScriptedModel(List.of(prompt -> text("ok", 10, 1)));
        AgentSpec cockpitOnly = new AgentSpec(AgentId.COMPLIANCE,
                List.of(new CapabilityDescriptor("get_mandate_cockpit", AgentId.COMPLIANCE, "Mandate gauges")));

        runtime(model).run(cockpitOnly, new AgentTask("conv-2", "Hello", "AMUNDI-EUR-ISR"), Budget.DEFAULT);

        assertThat(model.toolNames.get(0)).containsExactly("get_mandate_cockpit");
    }

    @Test
    void a_model_asking_for_a_tool_the_agent_does_not_own_never_reaches_that_tool() {
        ScriptedModel model = new ScriptedModel(List.of(prompt -> toolCall("prepare_order_draft", COCKPIT_CALL, 10, 1)));
        AgentSpec cockpitOnly = new AgentSpec(AgentId.COMPLIANCE,
                List.of(new CapabilityDescriptor("get_mandate_cockpit", AgentId.COMPLIANCE, "Mandate gauges")));

        AgentRun run = runtime(model).run(cockpitOnly, new AgentTask("conv-3", "Draft it", "AMUNDI-EUR-ISR"), Budget.DEFAULT);

        assertThat(run.outcome()).isEqualTo(RequestOutcome.UNAVAILABLE);
        assertThat(run.widgets()).isEmpty();
        assertThat(run.capabilitiesCalled()).isEmpty();
    }

    @Test
    void a_model_that_keeps_calling_tools_is_stopped_by_the_model_call_budget_with_partial_widgets() {
        ScriptedModel model = new ScriptedModel(List.of(prompt -> toolCall("get_mandate_cockpit", COCKPIT_CALL, 10, 1)));

        AgentRun run = runtime(model).run(compliance, new AgentTask("conv-4", "Loop", "AMUNDI-EUR-ISR"), new Budget(8, 2));

        assertThat(run.outcome()).isEqualTo(RequestOutcome.BUDGET_EXCEEDED);
        assertThat(run.modelCalls()).isEqualTo(2);
        assertThat(model.calls).isEqualTo(2);
        assertThat(run.widgets()).extracting(CopilotWidget::type).containsExactly("cockpit", "cockpit");
        assertThat(memory.get("conv-4")).hasSize(1);
    }

    @Test
    void the_tool_call_budget_stops_the_loop_before_the_extra_tool_runs() {
        ScriptedModel model = new ScriptedModel(List.of(prompt -> toolCall("get_mandate_cockpit", COCKPIT_CALL, 10, 1)));

        AgentRun run = runtime(model).run(compliance, new AgentTask("conv-5", "Loop", "AMUNDI-EUR-ISR"), new Budget(1, 4));

        assertThat(run.outcome()).isEqualTo(RequestOutcome.BUDGET_EXCEEDED);
        assertThat(run.capabilitiesCalled()).containsExactly("get_mandate_cockpit");
        assertThat(run.widgets()).hasSize(1);
    }

    @Test
    void a_provider_failure_after_a_tool_call_keeps_the_widgets_already_gathered() {
        ScriptedModel model = new ScriptedModel(List.of(
                prompt -> toolCall("get_mandate_cockpit", COCKPIT_CALL, 10, 1),
                prompt -> {
                    throw new IllegalStateException("provider down");
                }));

        AgentRun run = runtime(model).run(compliance, new AgentTask("conv-6", "Cockpit?", "AMUNDI-EUR-ISR"), Budget.DEFAULT);

        assertThat(run.outcome()).isEqualTo(RequestOutcome.UNAVAILABLE);
        assertThat(run.widgets()).extracting(CopilotWidget::type).containsExactly("cockpit");
        assertThat(run.modelCalls()).isEqualTo(2);
    }

    private static ChatResponse toolCall(String tool, String arguments, int input, int output) {
        AssistantMessage message = new AssistantMessage("", Map.of(),
                List.of(new AssistantMessage.ToolCall("call-1", "function", tool, arguments)));
        return new ChatResponse(List.of(new Generation(message)), usage(input, output));
    }

    private static ChatResponse text(String reply, int input, int output) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(reply))), usage(input, output));
    }

    private static ChatResponseMetadata usage(int input, int output) {
        return ChatResponseMetadata.builder().usage(new DefaultUsage(input, output)).build();
    }

    private static final class ScriptedModel implements ChatModel {
        private final List<Function<Prompt, ChatResponse>> script;
        final List<List<String>> toolNames = new ArrayList<>();
        int calls;

        ScriptedModel(List<Function<Prompt, ChatResponse>> script) {
            this.script = script;
        }

        @Override
        public ChatResponse call(Prompt prompt) {
            ToolCallingChatOptions options = (ToolCallingChatOptions) prompt.getOptions();
            toolNames.add(options.getToolCallbacks().stream().map(ToolCallback::getToolDefinition)
                    .map(definition -> definition.name()).toList());
            Function<Prompt, ChatResponse> step = script.get(Math.min(calls, script.size() - 1));
            calls++;
            return step.apply(prompt);
        }
    }
}
