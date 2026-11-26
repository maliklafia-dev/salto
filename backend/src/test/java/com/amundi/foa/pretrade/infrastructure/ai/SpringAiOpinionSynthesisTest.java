package com.amundi.foa.pretrade.infrastructure.ai;

import com.amundi.foa.pretrade.application.opinion.OpinionMode;
import com.amundi.foa.pretrade.application.opinion.OpinionSynthesis.SynthesisResult;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.model.tool.ToolCallingChatOptions;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

class SpringAiOpinionSynthesisTest {

    @Test
    void utf8_prompt_budget_is_checked_before_the_model_is_invoked() {
        AtomicInteger calls = new AtomicInteger();
        ChatModel model = prompt -> {
            calls.incrementAndGet();
            return response("Unexpected call");
        };

        try (SpringAiOpinionSynthesis synthesis = new SpringAiOpinionSynthesis(model, "Explain evidence", "test-model", true)) {
            SynthesisResult result = synthesis.synthesize("漢".repeat(14_000), OpinionMode.FAST, 1000);

            assertThat(result.outcome()).isEqualTo("BUDGET_EXCEEDED");
            assertThat(result.modelCalls()).isZero();
            assertThat(result.inputTokens()).isZero();
            assertThat(calls).hasValue(0);
        }
    }

    @Test
    void synthesis_disables_tools_and_sets_the_output_limit_for_each_mode() {
        for (OpinionMode mode : OpinionMode.values()) {
            ChatModel model = prompt -> {
                ToolCallingChatOptions options = (ToolCallingChatOptions) prompt.getOptions();
                assertThat(options.getToolCallbacks()).isEmpty();
                assertThat(options.getToolNames()).isEmpty();
                assertThat(options.getInternalToolExecutionEnabled()).isFalse();
                assertThat(options.getMaxTokens()).isEqualTo(mode == OpinionMode.FAST ? 800 : 2000);
                return response("Evidence reviewed");
            };

            try (SpringAiOpinionSynthesis synthesis = new SpringAiOpinionSynthesis(model, "Explain evidence", "test-model", true)) {
                SynthesisResult result = synthesis.synthesize("Verified evidence", mode, 1000);

                assertThat(result.outcome()).isEqualTo("COMPLETED");
                assertThat(result.modelCalls()).isEqualTo(1);
            }
        }
    }

    @Test
    void missing_provider_usage_is_reported_as_unknown_instead_of_zero() {
        try (SpringAiOpinionSynthesis synthesis = new SpringAiOpinionSynthesis(
                prompt -> response("Evidence reviewed"), "Explain evidence", "test-model", true)) {
            SynthesisResult result = synthesis.synthesize("Verified evidence", OpinionMode.FAST, 1000);

            assertThat(result.outcome()).isEqualTo("COMPLETED");
            assertThat(result.modelCalls()).isEqualTo(1);
            assertThat(result.inputTokens()).isEqualTo(-1);
            assertThat(result.outputTokens()).isEqualTo(-1);
        }
    }

    @Test
    void a_short_deadline_cancels_a_stalled_model_without_reporting_invented_usage() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch interrupted = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        ChatModel model = prompt -> {
            started.countDown();
            try {
                release.await();
            } catch (InterruptedException cancelled) {
                interrupted.countDown();
                Thread.currentThread().interrupt();
            }
            return response("Late response");
        };

        try (SpringAiOpinionSynthesis synthesis = new SpringAiOpinionSynthesis(model, "Explain evidence", "test-model", true)) {
            SynthesisResult result = assertTimeoutPreemptively(Duration.ofSeconds(2),
                    () -> synthesis.synthesize("Verified evidence", OpinionMode.FAST, 200));

            assertThat(started.await(1, TimeUnit.SECONDS)).isTrue();
            assertThat(result.outcome()).isEqualTo("TIMEOUT");
            assertThat(result.text()).isEmpty();
            assertThat(result.modelCalls()).isEqualTo(1);
            assertThat(result.inputTokens()).isEqualTo(-1);
            assertThat(interrupted.await(1, TimeUnit.SECONDS)).isTrue();
        } finally {
            release.countDown();
        }
    }

    @Test
    void an_unexpected_model_tool_call_is_discarded() {
        AssistantMessage toolRequest = new AssistantMessage("", Map.of(), List.of(
                new AssistantMessage.ToolCall("call-1", "function", "prepare_order_draft", "{}")));
        ChatModel model = prompt -> new ChatResponse(List.of(new Generation(toolRequest)));

        try (SpringAiOpinionSynthesis synthesis = new SpringAiOpinionSynthesis(model, "Explain evidence", "test-model", true)) {
            SynthesisResult result = synthesis.synthesize("Verified evidence", OpinionMode.FAST, 1000);

            assertThat(result.outcome()).isEqualTo("UNVERIFIED");
            assertThat(result.text()).isEmpty();
            assertThat(result.modelCalls()).isEqualTo(1);
        }
    }

    private static ChatResponse response(String content) {
        return new ChatResponse(List.of(new Generation(new AssistantMessage(content))));
    }
}
