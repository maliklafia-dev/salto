package com.amundi.foa.pretrade.infrastructure.ai;

import com.amundi.foa.pretrade.application.copilot.AgentId;
import com.amundi.foa.pretrade.application.copilot.AgentRouter;
import com.amundi.foa.pretrade.application.copilot.Budget;
import com.amundi.foa.pretrade.application.copilot.CapabilityRegistry;
import com.amundi.foa.pretrade.application.copilot.CopilotOrchestrator;
import com.amundi.foa.pretrade.application.copilot.FidelityVerifier;
import com.amundi.foa.pretrade.application.copilot.ReverificationMemory;
import com.amundi.foa.pretrade.application.port.in.MarketInsightQuery;
import com.amundi.foa.pretrade.application.port.in.RiskLensQuery;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.model.tool.DefaultToolCallingManager;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;

@Configuration(proxyBeanMethods = false)
public class AiConfiguration {

    static final String MISSING_KEY = "not-configured";
    private static final int MEMORY_WINDOW = 30;

    @Bean
    ChatMemory chatMemory() {
        return MessageWindowChatMemory.builder().maxMessages(MEMORY_WINDOW).build();
    }

    @Bean
    CopilotCapabilities copilotCapabilities(CopilotToolsFactory toolsFactory, RiskLensQuery riskLens, MarketInsightQuery insights) {
        List<ToolSet> toolSets = new ArrayList<>(List.of(ToolSet.compliance(toolsFactory), RiskTools.toolSet(riskLens)));
        toolSets.addAll(MarketTools.toolSets(insights));
        return new CopilotCapabilities(toolSets);
    }

    @Bean
    SpringAiRouterModel routerModel(ChatModel chatModel, @Value("${copilot.router.model:claude-haiku-4-5}") String model,
                                    @Value("${copilot.router.enabled:true}") boolean routerEnabled,
                                    @Value("${spring.ai.anthropic.api-key:" + MISSING_KEY + "}") String apiKey) {
        return new SpringAiRouterModel(chatModel, model, routerEnabled && configured(apiKey));
    }

    /**
     * Exposes the registered capabilities to any MCP client through the Spring AI MCP server (SSE endpoint).
     */
    @Bean
    ToolCallbackProvider preTradeMcpTools(CopilotCapabilities capabilities) {
        return capabilities.mcpProvider();
    }

    /**
     * The agent runtime gets its own tool calling manager with no resolver, so a model can only run the tools given
     * to its agent for the current request, never a tool found among the application beans.
     */
    @Bean
    SpringAiAgentRuntime agentRuntime(ChatModel chatModel, ChatMemory chatMemory,
                                      CopilotCapabilities capabilities,
                                      @Value("classpath:prompts/copilot-system.md") Resource compliancePrompt,
                                      @Value("classpath:prompts/risk-agent.md") Resource riskPrompt,
                                      @Value("classpath:prompts/market-context-agent.md") Resource marketPrompt,
                                      @Value("classpath:prompts/fundamental-agent.md") Resource fundamentalPrompt,
                                      @Value("classpath:prompts/technical-agent.md") Resource technicalPrompt,
                                      @Value("${spring.ai.anthropic.api-key:" + MISSING_KEY + "}") String apiKey)
            throws IOException {
        boolean enabled = configured(apiKey);
        Map<AgentId, String> prompts = Map.of(AgentId.COMPLIANCE, compliancePrompt.getContentAsString(StandardCharsets.UTF_8),
                AgentId.QUANT_RISK, riskPrompt.getContentAsString(StandardCharsets.UTF_8),
                AgentId.MARKET_CONTEXT, marketPrompt.getContentAsString(StandardCharsets.UTF_8),
                AgentId.FUNDAMENTAL, fundamentalPrompt.getContentAsString(StandardCharsets.UTF_8),
                AgentId.TECHNICAL, technicalPrompt.getContentAsString(StandardCharsets.UTF_8));
        return new SpringAiAgentRuntime(chatModel, DefaultToolCallingManager.builder().build(), chatMemory, capabilities, prompts,
                enabled);
    }

    @Bean
    CopilotOrchestrator copilotOrchestrator(CopilotCapabilities capabilities, SpringAiAgentRuntime agentRuntime,
                                            SpringAiRouterModel routerModel,
                                            @Value("${copilot.budget.max-tool-calls:8}") int maxToolCalls,
                                            @Value("${copilot.budget.max-model-calls:4}") int maxModelCalls) {
        CapabilityRegistry registry = capabilities.registry();
        return new CopilotOrchestrator(registry, new ToolCallbackCapabilityExecutor(capabilities), agentRuntime,
                new Budget(maxToolCalls, maxModelCalls), System::currentTimeMillis,
                new AgentRouter(CopilotOrchestrator.declaredAgents(registry), routerModel), new FidelityVerifier(),
                new ReverificationMemory());
    }

    private static boolean configured(String apiKey) {
        return apiKey != null && !apiKey.isBlank() && !MISSING_KEY.equals(apiKey);
    }
}
