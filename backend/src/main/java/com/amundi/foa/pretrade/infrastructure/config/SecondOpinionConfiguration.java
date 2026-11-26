package com.amundi.foa.pretrade.infrastructure.config;

import com.amundi.foa.pretrade.application.opinion.OpinionSynthesis;
import com.amundi.foa.pretrade.application.opinion.SecondOpinionService;
import com.amundi.foa.pretrade.application.port.in.MarketInsightQuery;
import com.amundi.foa.pretrade.application.port.in.RiskLensQuery;
import com.amundi.foa.pretrade.application.service.OpinionEvidenceService;
import com.amundi.foa.pretrade.application.service.PreTradeContextLoader;
import com.amundi.foa.pretrade.domain.compliance.ComplianceEngine;
import com.amundi.foa.pretrade.domain.port.AuditLog;
import com.amundi.foa.pretrade.domain.port.InstrumentCatalog;
import com.amundi.foa.pretrade.domain.simulation.SimulationEngine;
import com.amundi.foa.pretrade.infrastructure.ai.SpringAiOpinionSynthesis;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;

@Configuration(proxyBeanMethods = false)
public class SecondOpinionConfiguration {
    @Bean
    OpinionEvidenceService opinionEvidence(PreTradeContextLoader contexts, SimulationEngine simulation,
                                           ComplianceEngine compliance, RiskLensQuery risk, MarketInsightQuery market,
                                           InstrumentCatalog catalog) {
        return new OpinionEvidenceService(contexts, simulation, compliance, risk, market, catalog);
    }

    @Bean(destroyMethod = "close")
    SpringAiOpinionSynthesis opinionSynthesis(ChatModel model,
                                              @Value("classpath:prompts/synthesis-agent.md") Resource prompt,
                                              @Value("${spring.ai.anthropic.chat.options.model:claude-sonnet-4-5}") String modelId,
                                              @Value("${spring.ai.anthropic.api-key:not-configured}") String key) throws IOException {
        boolean enabled = key != null && !key.isBlank() && !"not-configured".equals(key);
        return new SpringAiOpinionSynthesis(model, prompt.getContentAsString(StandardCharsets.UTF_8), modelId, enabled);
    }

    @Bean(destroyMethod = "close")
    SecondOpinionService secondOpinionUseCase(OpinionEvidenceService evidence, OpinionSynthesis synthesis, AuditLog audit, Clock clock) {
        return new SecondOpinionService(evidence, synthesis, audit, clock);
    }
}

