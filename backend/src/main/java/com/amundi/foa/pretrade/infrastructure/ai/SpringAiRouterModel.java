package com.amundi.foa.pretrade.infrastructure.ai;

import com.amundi.foa.pretrade.application.copilot.AgentId;
import com.amundi.foa.pretrade.application.copilot.RouterModel;
import com.amundi.foa.pretrade.application.copilot.TokenUsage;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.EmptyUsage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;

/**
 * Asks a small model which agent should answer an ambiguous question. The answer is only a candidate agent id; the
 * router validates it against the declared agents.
 */
public class SpringAiRouterModel implements RouterModel {

    private static final Logger LOG = LoggerFactory.getLogger(SpringAiRouterModel.class);
    private static final int MAX_OUTPUT_TOKENS = 200;
    private static final String INSTRUCTIONS = """
            You route a portfolio manager's question to one agent. Reply with the agent id only, nothing else.
            Agents: compliance (mandate rules, simulations, orders, exposures), quant-risk (volatility, VaR, drawdown, stress), \
            market-context (news, geopolitics, central banks, governments), fundamental (valuation, margins, debt, growth), \
            technical (trends, moving averages, RSI, momentum).""";

    private final ChatModel chatModel;
    private final String model;
    private final boolean enabled;

    public SpringAiRouterModel(ChatModel chatModel, String model, boolean enabled) {
        this.chatModel = chatModel;
        this.model = model;
        this.enabled = enabled;
    }

    @Override
    public boolean isAvailable() {
        return enabled;
    }

    @Override
    public Optional<RouterAnswer> choose(String question, List<AgentId> agents) {
        String declared = agents.stream().map(AgentId::value).collect(Collectors.joining(", "));
        ChatOptions options = ChatOptions.builder().model(model).maxTokens(MAX_OUTPUT_TOKENS).temperature(0.0).build();
        List<Message> messages = List.of(new SystemMessage(INSTRUCTIONS + "\nAllowed ids: " + declared), new UserMessage(question));
        try {
            ChatResponse response = chatModel.call(new Prompt(messages, options));
            String text = response.getResult().getOutput().getText();
            String id = text == null ? "" : text.strip().split("\\s+")[0].toLowerCase(Locale.ROOT).replaceAll("[^a-z-]", "");
            return Optional.of(new RouterAnswer(id, usage(response)));
        } catch (RuntimeException failure) {
            LOG.warn("Routing model failed: {}", failure.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    private static TokenUsage usage(ChatResponse response) {
        Usage usage = response.getMetadata() == null ? null : response.getMetadata().getUsage();
        if (usage == null || usage instanceof EmptyUsage) {
            return TokenUsage.NONE;
        }
        return new TokenUsage(usage.getPromptTokens() == null ? null : usage.getPromptTokens().longValue(),
                usage.getCompletionTokens() == null ? null : usage.getCompletionTokens().longValue());
    }
}
