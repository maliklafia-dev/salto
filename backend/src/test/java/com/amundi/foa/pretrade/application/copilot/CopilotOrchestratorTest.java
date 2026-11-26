package com.amundi.foa.pretrade.application.copilot;

import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.application.InvalidRequestException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class CopilotOrchestratorTest {

    private static final AgentId MARKET = new AgentId("market");
    private static final String SECRET = "confidential-test-sentinel";

    private final CapabilityRegistry registry = new CapabilityRegistry(List.of(
            new CapabilityDescriptor("get_mandate_cockpit", AgentId.COMPLIANCE, "Mandate gauges"),
            new CapabilityDescriptor("check_pretrade_compliance", AgentId.COMPLIANCE, "Pre-trade rules"),
            new CapabilityDescriptor("get_quotes", MARKET, "Quotes")));
    private final FakeExecutor executor = new FakeExecutor();
    private final FakeRuntime runtime = new FakeRuntime();
    private final AtomicLong clock = new AtomicLong(1_000);
    private final Budget budget = new Budget(5, 3);
    private final CopilotOrchestrator orchestrator =
            new CopilotOrchestrator(registry, executor, runtime, budget, clock::get);

    @Test
    void a_capability_command_runs_directly_without_any_model_call() {
        runtime.available = false;
        CopilotRequest request = new CopilotRequest("conv-1", "Cockpit", "AMUNDI-EUR-ISR",
                new CapabilityCall("get_mandate_cockpit", "{\"portfolioId\":\"AMUNDI-EUR-ISR\"}"));

        CopilotReply reply = orchestrator.handle(request);

        assertThat(runtime.runs).isEmpty();
        assertThat(executor.calls).extracting(CapabilityCall::capabilityId).containsExactly("get_mandate_cockpit");
        assertThat(executor.portfolios).containsExactly("AMUNDI-EUR-ISR");
        assertThat(reply.widgets()).extracting(CopilotWidget::type).containsExactly("cockpit");
        assertThat(reply.trace().route()).isEqualTo(Route.DIRECT);
        assertThat(reply.trace().modelCalls()).isEqualTo(0);
        assertThat(reply.trace().capabilitiesCalled()).containsExactly("get_mandate_cockpit");
        assertThat(reply.trace().outcome()).isEqualTo(RequestOutcome.COMPLETED);
    }

    @Test
    void an_unknown_capability_command_is_rejected_without_running_anything() {
        CopilotReply reply = orchestrator.handle(new CopilotRequest("conv-1", "x", "AMUNDI-EUR-ISR",
                new CapabilityCall("delete_everything", "{}")));

        assertThat(executor.calls).isEmpty();
        assertThat(runtime.runs).isEmpty();
        assertThat(reply.reply()).contains("delete_everything");
        assertThat(reply.trace().outcome()).isEqualTo(RequestOutcome.REJECTED);
    }

    @Test
    void invalid_command_arguments_are_rejected_with_their_validation_message() {
        executor.failure = new InvalidRequestException("Unknown portfolio");

        CopilotReply reply = orchestrator.handle(new CopilotRequest("conv-1", "x", "NOPE",
                new CapabilityCall("get_mandate_cockpit", "{}")));

        assertThat(reply.reply()).contains("Unknown portfolio");
        assertThat(reply.trace().outcome()).isEqualTo(RequestOutcome.REJECTED);
    }

    @Test
    void free_text_goes_to_the_compliance_agent_with_only_its_own_capabilities() {
        runtime.next = new AgentRun("Energy is 11.85%", List.of(new CopilotWidget("exposure", "11.85")),
                List.of("look_through_exposure"), 2, new TokenUsage(1200L, 80L), RequestOutcome.COMPLETED);

        CopilotReply reply = orchestrator.handle(CopilotRequest.freeText("conv-2", "Energy exposure?", "AMUNDI-EUR-ISR"));

        assertThat(runtime.runs).hasSize(1);
        AgentSpec agent = runtime.agents.get(0);
        assertThat(agent.id()).isEqualTo(AgentId.COMPLIANCE);
        assertThat(agent.capabilityIds()).containsExactly("get_mandate_cockpit", "check_pretrade_compliance");
        assertThat(runtime.runs.get(0)).isEqualTo(new AgentTask("conv-2", "Energy exposure?", "AMUNDI-EUR-ISR"));
        assertThat(runtime.budgets).containsExactly(budget);
        assertThat(reply.reply()).isEqualTo("Energy is 11.85%");
        assertThat(reply.widgets()).extracting(CopilotWidget::type).containsExactly("exposure");
        assertThat(reply.trace().route()).isEqualTo(Route.AGENT);
        assertThat(reply.trace().agentId()).isEqualTo("compliance");
    }

    @Test
    void free_text_without_a_configured_model_returns_the_not_configured_message() {
        runtime.available = false;

        CopilotReply reply = orchestrator.handle(CopilotRequest.freeText("conv-3", "Hello", "AMUNDI-EUR-ISR"));

        assertThat(runtime.runs).isEmpty();
        assertThat(reply.reply()).isEqualTo(CopilotOrchestrator.NOT_CONFIGURED);
        assertThat(reply.trace().outcome()).isEqualTo(RequestOutcome.NOT_CONFIGURED);
        assertThat(orchestrator.isLanguageModelAvailable()).isFalse();
    }

    @Test
    void a_failing_model_never_reaches_the_caller() {
        runtime.failure = new IllegalStateException("provider down " + SECRET);

        CopilotReply reply = orchestrator.handle(CopilotRequest.freeText("conv-4", "Hello", "AMUNDI-EUR-ISR"));

        assertThat(reply.reply()).isEqualTo(CopilotOrchestrator.UNAVAILABLE);
        assertThat(reply.trace().outcome()).isEqualTo(RequestOutcome.UNAVAILABLE);
    }

    @Test
    void a_spent_budget_returns_the_partial_widgets_with_an_explicit_message() {
        runtime.next = new AgentRun("", List.of(new CopilotWidget("simulation", "partial")),
                List.of("simulate_portfolio_impact", "simulate_portfolio_impact"), 3, TokenUsage.NONE,
                RequestOutcome.BUDGET_EXCEEDED);

        CopilotReply reply = orchestrator.handle(CopilotRequest.freeText("conv-5", "Try every size", "AMUNDI-EUR-ISR"));

        assertThat(reply.reply()).isEqualTo(CopilotOrchestrator.BUDGET_EXCEEDED);
        assertThat(reply.widgets()).extracting(CopilotWidget::type).containsExactly("simulation");
        assertThat(reply.trace().outcome()).isEqualTo(RequestOutcome.BUDGET_EXCEEDED);
    }

    @Test
    void the_trace_reports_cost_and_duration_without_message_text_or_secrets() {
        runtime.onRun = () -> clock.addAndGet(250);
        runtime.next = new AgentRun("ok", List.of(), List.of("get_mandate_cockpit", "check_pretrade_compliance"), 2,
                new TokenUsage(900L, 60L), RequestOutcome.COMPLETED);
        String message = "Confidential plan with key " + SECRET;

        ExecutionTrace trace = orchestrator.handle(CopilotRequest.freeText("conv-6", message, "AMUNDI-EUR-ISR")).trace();

        assertThat(trace.capabilitiesCalled()).containsExactly("get_mandate_cockpit", "check_pretrade_compliance");
        assertThat(trace.modelCalls()).isEqualTo(2);
        assertThat(trace.tokens()).isEqualTo(new TokenUsage(900L, 60L));
        assertThat(trace.durationMillis()).isEqualTo(250L);
        assertThat(trace.toString()).doesNotContain("Confidential", SECRET);
    }

    @Test
    void a_direct_trace_reports_no_tokens() {
        ExecutionTrace trace = orchestrator.handle(new CopilotRequest("conv-7", "Cockpit", "AMUNDI-EUR-ISR",
                new CapabilityCall("get_mandate_cockpit", "{}"))).trace();

        assertThat(trace.tokens()).isEqualTo(TokenUsage.NONE);
        assertThat(trace.agentId()).isEqualTo("compliance");
    }

    private static final class FakeExecutor implements CapabilityExecutor {
        final List<CapabilityCall> calls = new ArrayList<>();
        final List<String> portfolios = new ArrayList<>();
        RuntimeException failure;

        @Override
        public List<CopilotWidget> execute(CapabilityCall call, String portfolioId) {
            calls.add(call);
            portfolios.add(portfolioId);
            if (failure != null) {
                throw failure;
            }
            return List.of(new CopilotWidget("cockpit", "gauges"));
        }
    }

    private static final class FakeRuntime implements AgentRuntime {
        boolean available = true;
        final List<AgentSpec> agents = new ArrayList<>();
        final List<AgentTask> runs = new ArrayList<>();
        final List<Budget> budgets = new ArrayList<>();
        AgentRun next = new AgentRun("ok", List.of(), List.of(), 1, TokenUsage.NONE, RequestOutcome.COMPLETED);
        RuntimeException failure;
        Runnable onRun = () -> { };

        @Override
        public boolean isAvailable() {
            return available;
        }

        @Override
        public AgentRun run(AgentSpec agent, AgentTask task, Budget budget) {
            agents.add(agent);
            runs.add(task);
            budgets.add(budget);
            onRun.run();
            if (failure != null) {
                throw failure;
            }
            return next;
        }
    }
}
