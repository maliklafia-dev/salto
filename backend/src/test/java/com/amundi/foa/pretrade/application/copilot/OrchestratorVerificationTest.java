package com.amundi.foa.pretrade.application.copilot;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class OrchestratorVerificationTest {

    private final CapabilityRegistry registry = new CapabilityRegistry(List.of(
            new CapabilityDescriptor("get_mandate_cockpit", AgentId.COMPLIANCE, "Mandate gauges"),
            new CapabilityDescriptor("get_risk_lens", AgentId.QUANT_RISK, "Risk lens")));
    private final List<AgentTask> tasks = new ArrayList<>();
    private final List<AgentSpec> agents = new ArrayList<>();
    private final List<AgentRun> script = new ArrayList<>();
    private final RouterModel noModel = new RouterModel() {
        @Override
        public boolean isAvailable() {
            return false;
        }

        @Override
        public Optional<RouterAnswer> choose(String question, List<AgentId> declared) {
            return Optional.empty();
        }
    };
    private final ReverificationMemory memory = new ReverificationMemory();
    private final CopilotOrchestrator orchestrator = new CopilotOrchestrator(registry, (call, fund) -> List.of(), new AgentRuntime() {
        @Override
        public boolean isAvailable() {
            return true;
        }

        @Override
        public AgentRun run(AgentSpec agent, AgentTask task, Budget budget) {
            agents.add(agent);
            tasks.add(task);
            return script.remove(0);
        }
    }, Budget.DEFAULT, () -> 0L, new AgentRouter(List.of(AgentId.COMPLIANCE, AgentId.QUANT_RISK), noModel),
            new FidelityVerifier(), memory);

    private static AgentRun run(String reply, double var99) {
        return new AgentRun(reply, List.of(new CopilotWidget("riskLens", Map.of("historicalVar99", var99))), List.of("get_risk_lens"),
                2, TokenUsage.NONE, RequestOutcome.COMPLETED);
    }

    @Test
    void a_risk_question_goes_to_the_risk_agent_and_its_reply_carries_the_verification() {
        script.add(run("La VaR 99 % passe à 2,69 %.", 0.02692046));

        CopilotReply reply = orchestrator.handle(CopilotRequest.freeText("conv-1", "Quelle VaR après le swap ?", "AMUNDI-EUR-ISR"));

        assertThat(agents.get(0).id()).isEqualTo(AgentId.QUANT_RISK);
        assertThat(agents.get(0).capabilityIds()).containsExactly("get_risk_lens");
        assertThat(reply.trace().agentId()).isEqualTo("quant-risk");
        assertThat(reply.verification().applicable()).isTrue();
        assertThat(reply.verification().verified()).isTrue();
        assertThat(reply.answerId()).isNotBlank();
    }

    @Test
    void a_flagged_reply_can_be_re_verified_once_by_the_same_agent_with_its_flags() {
        script.add(run("La VaR 99 % passe à 3,10 %.", 0.02692046));
        CopilotReply first = orchestrator.handle(CopilotRequest.freeText("conv-2", "Quelle VaR après le swap ?", "AMUNDI-EUR-ISR"));
        assertThat(first.verification().flags()).hasSize(1);

        script.add(run("La VaR 99 % passe à 2,69 %.", 0.02692046));
        CopilotReply second = orchestrator.handle(CopilotRequest.reverify("conv-2", "AMUNDI-EUR-ISR", first.answerId()));

        assertThat(agents).extracting(AgentSpec::id).containsExactly(AgentId.QUANT_RISK, AgentId.QUANT_RISK);
        assertThat(tasks.get(1).message()).contains("Quelle VaR après le swap ?", "3,10");
        assertThat(second.verification().verified()).isTrue();

        CopilotReply third = orchestrator.handle(CopilotRequest.reverify("conv-2", "AMUNDI-EUR-ISR", first.answerId()));
        assertThat(third.trace().outcome()).isEqualTo(RequestOutcome.REJECTED);
        assertThat(tasks).hasSize(2);
    }

    @Test
    void an_unknown_reply_cannot_be_re_verified() {
        CopilotReply reply = orchestrator.handle(CopilotRequest.reverify("conv-3", "AMUNDI-EUR-ISR", "nope"));

        assertThat(reply.trace().outcome()).isEqualTo(RequestOutcome.REJECTED);
        assertThat(tasks).isEmpty();
    }

    @Test
    void the_re_verification_memory_stays_bounded() {
        for (int index = 0; index < ReverificationMemory.CAPACITY + 50; index++) {
            memory.remember("answer-" + index, new ReverificationMemory.Pending(AgentId.COMPLIANCE, "c", "f", "q",
                    Verification.notApplicable(), false));
        }

        assertThat(memory.size()).isEqualTo(ReverificationMemory.CAPACITY);
        assertThat(memory.find("answer-0")).isEmpty();
    }
}
