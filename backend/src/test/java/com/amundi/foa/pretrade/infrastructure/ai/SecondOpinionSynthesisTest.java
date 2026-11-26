package com.amundi.foa.pretrade.infrastructure.ai;

import com.amundi.foa.pretrade.application.opinion.OpinionMode;
import com.amundi.foa.pretrade.application.port.in.SecondOpinionUseCase;
import com.amundi.foa.pretrade.domain.opinion.OpinionThresholds;
import com.amundi.foa.pretrade.domain.opinion.OpinionWeights;
import com.amundi.foa.pretrade.infrastructure.PreTradeCopilotApplication;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest(classes = PreTradeCopilotApplication.class, properties = {
        "market.live-enabled=false", "spring.ai.anthropic.api-key=test-key-for-mocked-model",
        "spring.ai.mcp.server.enabled=false", "copilot.audit.url=jdbc:h2:mem:opinion-model-tests;DB_CLOSE_DELAY=-1"
})
class SecondOpinionSynthesisTest {

    @Autowired
    private SecondOpinionUseCase opinions;

    @Autowired
    private ObjectMapper json;

    @MockitoBean
    private ChatModel model;

    @Test
    void configured_synthesis_calls_the_model_and_reports_its_observed_usage() {
        when(model.call(any(Prompt.class))).thenReturn(response("Les données de démonstration demandent une revue humaine.", 150));

        JsonNode opinion = evaluate(OpinionMode.FAST);

        verify(model, times(1)).call(any(Prompt.class));
        assertThat(opinion.path("trace").path("modelCalls").asInt()).isEqualTo(1);
        assertThat(opinion.path("trace").path("inputTokens").asInt()).isEqualTo(150);
        assertThat(opinion.path("trace").path("outcome").asText()).isEqualTo("COMPLETED");
        assertThat(opinion.path("verification").path("performed").asBoolean()).isTrue();
        assertThat(opinion.path("rationale").asText()).contains("Les données de démonstration");
    }

    @Test
    void ungrounded_model_numbers_and_providers_are_not_presented_as_facts() {
        when(model.call(any(Prompt.class))).thenReturn(response("Yahoo confirme une hausse de 987654321.123%.", 150));

        JsonNode opinion = evaluate(OpinionMode.DEEP);

        verify(model, times(1)).call(any(Prompt.class));
        assertThat(opinion.path("trace").path("outcome").asText()).isEqualTo("UNVERIFIED");
        assertThat(opinion.path("verification").path("flags").size()).isPositive();
        assertThat(opinion.path("rationale").asText()).doesNotContain("987654321", "Yahoo confirme");
        assertThat(opinion.path("layers")).hasSize(4);
    }

    @Test
    void an_exhausted_model_token_budget_discards_the_synthesis_without_an_extra_call() {
        when(model.call(any(Prompt.class))).thenReturn(response("This must not be accepted as a bounded synthesis.", 40001));

        JsonNode opinion = evaluate(OpinionMode.FAST);

        verify(model, times(1)).call(any(Prompt.class));
        assertThat(opinion.path("trace").path("outcome").asText()).isEqualTo("BUDGET_EXCEEDED");
        assertThat(opinion.path("trace").path("inputTokens").asInt()).isEqualTo(40001);
        assertThat(opinion.path("rationale").asText()).doesNotContain("This must not be accepted");
    }

    @Test
    void model_failure_preserves_deterministic_layers_without_leaking_exception_details() {
        when(model.call(any(Prompt.class))).thenThrow(new IllegalStateException("upstream-secret-value"));

        JsonNode opinion = evaluate(OpinionMode.FAST);

        verify(model, times(1)).call(any(Prompt.class));
        assertThat(opinion.path("trace").path("outcome").asText()).isEqualTo("UNAVAILABLE");
        assertThat(opinion.path("layers")).hasSize(4);
        assertThat(opinion.toString()).doesNotContain("upstream-secret-value");
    }

    @Test
    void model_trade_directives_are_not_presented_as_decision_support() {
        when(model.call(any(Prompt.class))).thenReturn(response("Achetez immédiatement ASML et vendez TotalEnergies.", 150));

        JsonNode opinion = evaluate(OpinionMode.FAST);

        verify(model, times(1)).call(any(Prompt.class));
        assertThat(opinion.path("rationale").asText()).doesNotContain("Achetez immédiatement", "vendez TotalEnergies");
        assertThat(opinion.path("trace").path("outcome").asText()).isEqualTo("UNVERIFIED");
    }

    @Test
    void a_stalled_model_cannot_hold_a_fast_opinion_beyond_its_deadline() {
        CountDownLatch release = new CountDownLatch(1);
        when(model.call(any(Prompt.class))).thenAnswer(invocation -> {
            release.await(20, TimeUnit.SECONDS);
            return response("Late synthesis", 150);
        });

        try {
            JsonNode opinion = assertTimeoutPreemptively(Duration.ofSeconds(17), () -> evaluate(OpinionMode.FAST));
            verify(model, times(1)).call(any(Prompt.class));
            assertThat(opinion.path("trace").path("outcome").asText()).isEqualTo("TIMEOUT");
            assertThat(opinion.path("rationale").asText()).doesNotContain("Late synthesis");
        } finally {
            release.countDown();
        }
    }

    private JsonNode evaluate(OpinionMode mode) {
        return json.valueToTree(opinions.evaluate("AMUNDI-EUR-ISR", List.of(), OpinionWeights.DEFAULT,
                OpinionThresholds.DEFAULT, mode));
    }

    private ChatResponse response(String content, int inputTokens) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(content))),
                ChatResponseMetadata.builder().model("mock-synthesis").usage(new DefaultUsage(inputTokens, 20)).build());
    }
}
