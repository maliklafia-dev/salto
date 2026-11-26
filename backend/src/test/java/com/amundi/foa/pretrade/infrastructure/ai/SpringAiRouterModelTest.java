package com.amundi.foa.pretrade.infrastructure.ai;

import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.application.copilot.AgentId;
import com.amundi.foa.pretrade.application.copilot.RouterModel.RouterAnswer;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;

class SpringAiRouterModelTest {

    @Test
    void the_routing_model_answer_is_reduced_to_an_agent_id_with_its_token_usage() {
        SpringAiRouterModel router = new SpringAiRouterModel(prompt -> new ChatResponse(
                List.of(new Generation(new AssistantMessage("  fundamental\n"))),
                ChatResponseMetadata.builder().usage(new DefaultUsage(90, 2)).build()), "claude-haiku-4-5", true);

        Optional<RouterAnswer> answer = router.choose("Que penses-tu de ce titre ?", List.of(AgentId.COMPLIANCE, AgentId.FUNDAMENTAL));

        assertThat(answer).isPresent();
        assertThat(answer.get().agentId()).isEqualTo("fundamental");
        assertThat(answer.get().tokens().input()).isEqualTo(90L);
    }

    @Test
    void a_failing_routing_model_gives_no_answer() {
        SpringAiRouterModel router = new SpringAiRouterModel(prompt -> {
            throw new IllegalStateException("down");
        }, "claude-haiku-4-5", true);

        assertThat(router.choose("x", List.of(AgentId.COMPLIANCE))).isEmpty();
        assertThat(new SpringAiRouterModel(prompt -> null, "m", false).isAvailable()).isFalse();
    }
}
