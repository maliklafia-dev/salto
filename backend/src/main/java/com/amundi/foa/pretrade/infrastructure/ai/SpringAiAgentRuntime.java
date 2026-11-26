package com.amundi.foa.pretrade.infrastructure.ai;

import com.amundi.foa.pretrade.application.copilot.AgentId;
import com.amundi.foa.pretrade.application.copilot.AgentRun;
import com.amundi.foa.pretrade.application.copilot.AgentRuntime;
import com.amundi.foa.pretrade.application.copilot.AgentSpec;
import com.amundi.foa.pretrade.application.copilot.AgentTask;
import com.amundi.foa.pretrade.application.copilot.Budget;
import com.amundi.foa.pretrade.application.copilot.CopilotWidget;
import com.amundi.foa.pretrade.application.copilot.RequestOutcome;
import com.amundi.foa.pretrade.application.copilot.TokenUsage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.EmptyUsage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.tool.ToolCallback;

/**
 * Runs an agent with a user-controlled tool loop, so every model call and tool call is counted against the request
 * budget and the agent only sees the tools of its own capabilities.
 */
public class SpringAiAgentRuntime implements AgentRuntime {

    private static final Logger LOG = LoggerFactory.getLogger(SpringAiAgentRuntime.class);

    private final ChatModel chatModel;
    private final ToolCallingManager toolCallingManager;
    private final ChatMemory memory;
    private final CopilotCapabilities capabilities;
    private final Map<AgentId, String> systemPrompts;
    private final boolean enabled;

    public SpringAiAgentRuntime(ChatModel chatModel, ToolCallingManager toolCallingManager, ChatMemory memory,
                                CopilotCapabilities capabilities, Map<AgentId, String> systemPrompts, boolean enabled) {
        this.chatModel = chatModel;
        this.toolCallingManager = toolCallingManager;
        this.memory = memory;
        this.capabilities = capabilities;
        systemPrompts.forEach((agent, prompt) -> {
            if (prompt == null || prompt.isBlank()) {
                throw new IllegalArgumentException("Agent " + agent.value() + " has no system prompt");
            }
        });
        this.systemPrompts = Map.copyOf(systemPrompts);
        this.enabled = enabled;
    }

    @Override
    public boolean isAvailable() {
        return enabled;
    }

    @Override
    public AgentRun run(AgentSpec agent, AgentTask task, Budget budget) {
        WidgetCollector widgets = WidgetCollector.recording();
        AgentBudgetMeter meter = new AgentBudgetMeter(budget.maxToolCalls(), budget.maxModelCalls());
        List<ToolCallback> tools = capabilities.toolCallbacks(widgets, agent.capabilityIds()).stream()
                .<ToolCallback>map(tool -> new BudgetedToolCallback(tool, meter))
                .toList();
        ToolCallingChatOptions options = ToolCallingChatOptions.builder()
                .toolCallbacks(tools)
                .internalToolExecutionEnabled(false)
                .build();
        UserMessage question = new UserMessage("[Active portfolio: " + task.portfolioId() + "]\n" + task.message());
        String systemPrompt = systemPrompts.get(agent.id());
        if (systemPrompt == null) {
            throw new IllegalStateException("Agent " + agent.id().value() + " has no system prompt");
        }
        List<Message> history = new ArrayList<>();
        history.add(new SystemMessage(systemPrompt));
        history.addAll(memory.get(task.conversationId()));
        history.add(question);
        Prompt prompt = new Prompt(history, options);
        TokenUsage tokens = TokenUsage.NONE;
        try {
            meter.beforeModelCall();
            ChatResponse response = chatModel.call(prompt);
            tokens = tokens.plus(usage(response));
            while (response.hasToolCalls()) {
                ToolExecutionResult result = toolCallingManager.executeToolCalls(prompt, response);
                if (result.returnDirect()) {
                    memory.add(task.conversationId(), List.of(question));
                    return new AgentRun("", collected(widgets), meter.capabilitiesCalled(), meter.modelCalls(), tokens,
                            RequestOutcome.COMPLETED);
                }
                prompt = new Prompt(result.conversationHistory(), options);
                meter.beforeModelCall();
                response = chatModel.call(prompt);
                tokens = tokens.plus(usage(response));
            }
            AssistantMessage answer = response.getResult().getOutput();
            memory.add(task.conversationId(), List.of(question, answer));
            return new AgentRun(answer.getText(), collected(widgets), meter.capabilitiesCalled(), meter.modelCalls(), tokens,
                    RequestOutcome.COMPLETED);
        } catch (BudgetExhaustedException exhausted) {
            memory.add(task.conversationId(), List.of(question));
            return new AgentRun("", collected(widgets), meter.capabilitiesCalled(), meter.modelCalls(), tokens,
                    RequestOutcome.BUDGET_EXCEEDED);
        } catch (RuntimeException failure) {
            LOG.warn("Agent {} failed: {}", agent.id().value(), failure.getClass().getSimpleName());
            memory.add(task.conversationId(), List.of(question));
            return new AgentRun("", collected(widgets), meter.capabilitiesCalled(), meter.modelCalls(), tokens,
                    RequestOutcome.UNAVAILABLE);
        }
    }

    private static List<CopilotWidget> collected(WidgetCollector widgets) {
        return widgets.widgets().stream().map(widget -> new CopilotWidget(widget.type(), widget.data())).toList();
    }

    private static TokenUsage usage(ChatResponse response) {
        Usage usage = response.getMetadata() == null ? null : response.getMetadata().getUsage();
        if (usage == null || usage instanceof EmptyUsage) {
            return TokenUsage.NONE;
        }
        return new TokenUsage(toLong(usage.getPromptTokens()), toLong(usage.getCompletionTokens()));
    }

    private static Long toLong(Integer value) {
        return value == null ? null : value.longValue();
    }
}
