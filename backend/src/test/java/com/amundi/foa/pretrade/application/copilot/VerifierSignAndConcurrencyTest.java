package com.amundi.foa.pretrade.application.copilot;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class VerifierSignAndConcurrencyTest {

    private final FidelityVerifier verifier = new FidelityVerifier();
    private final List<Object> results = List.of(Map.of("oil", -0.0251, "momentum", 0.1147));

    @Test
    void a_loss_written_as_a_gain_is_flagged() {
        assertThat(verifier.verify("Le scénario pétrole donne +2,51 % de valeur.", results).flags()).hasSize(1);
        assertThat(verifier.verify("Le momentum est de -11,47 %.", results).flags()).hasSize(1);
    }

    @Test
    void a_loss_written_as_a_loss_is_verified() {
        assertThat(verifier.verify("Le scénario pétrole entraîne une perte de 2,51 %.", results).flags()).isEmpty();
        assertThat(verifier.verify("Le scénario pétrole : -2,51 %. Momentum : 11,47 %.", results).flags()).isEmpty();
    }

    @Test
    void numbers_of_plain_objects_are_read_from_their_text() {
        Object plain = new Object() {
            @Override
            public String toString() {
                return "beta=1.34";
            }
        };

        assertThat(verifier.verify("Le bêta est de 1,34.", List.of(plain)).flags()).isEmpty();
    }

    @Test
    void two_simultaneous_re_verifications_of_the_same_answer_run_only_once() throws InterruptedException {
        ReverificationMemory memory = new ReverificationMemory();
        memory.remember("answer-1", new ReverificationMemory.Pending(AgentId.COMPLIANCE, "c", "f", "q", Verification.notApplicable(), false));
        AtomicInteger claims = new AtomicInteger();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        for (int index = 0; index < 8; index++) {
            pool.submit(() -> {
                start.await();
                memory.claim("answer-1").ifPresent(pending -> claims.incrementAndGet());
                return null;
            });
        }
        start.countDown();
        pool.shutdown();
        pool.awaitTermination(5, TimeUnit.SECONDS);

        assertThat(claims.get()).isEqualTo(1);
    }

    @Test
    void with_a_single_model_call_budget_the_router_model_is_not_used() {
        CapabilityRegistry registry = new CapabilityRegistry(List.of(
                new CapabilityDescriptor("get_mandate_cockpit", AgentId.COMPLIANCE, "Mandate"),
                new CapabilityDescriptor("get_fundamentals", AgentId.FUNDAMENTAL, "Fundamentals")));
        AtomicInteger routerCalls = new AtomicInteger();
        RouterModel model = new RouterModel() {
            @Override
            public boolean isAvailable() {
                return true;
            }

            @Override
            public java.util.Optional<RouterAnswer> choose(String question, List<AgentId> agents) {
                routerCalls.incrementAndGet();
                return java.util.Optional.of(new RouterAnswer("fundamental", TokenUsage.NONE));
            }
        };
        CopilotOrchestrator orchestrator = new CopilotOrchestrator(registry, (call, fund) -> List.of(), new AgentRuntime() {
            @Override
            public boolean isAvailable() {
                return true;
            }

            @Override
            public AgentRun run(AgentSpec agent, AgentTask task, Budget budget) {
                return new AgentRun("ok", List.of(), List.of(), 1, TokenUsage.NONE, RequestOutcome.COMPLETED);
            }
        }, new Budget(4, 1), () -> 0L, new AgentRouter(CopilotOrchestrator.declaredAgents(registry), model), verifier,
                new ReverificationMemory());

        CopilotReply reply = orchestrator.handle(CopilotRequest.freeText("c", "Bonjour", "AMUNDI-EUR-ISR"));

        assertThat(routerCalls.get()).isEqualTo(0);
        assertThat(reply.trace().modelCalls()).isEqualTo(1);
    }
}
