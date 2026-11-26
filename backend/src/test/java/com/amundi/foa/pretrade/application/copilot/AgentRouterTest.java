package com.amundi.foa.pretrade.application.copilot;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class AgentRouterTest {

    private static final List<AgentId> AGENTS = List.of(AgentId.COMPLIANCE, AgentId.QUANT_RISK, AgentId.MARKET_CONTEXT,
            AgentId.FUNDAMENTAL, AgentId.TECHNICAL);

    private final ScriptedModel model = new ScriptedModel();
    private final AgentRouter router = new AgentRouter(AGENTS, model);

    @Test
    void clear_questions_are_routed_by_keywords_without_any_model_call() {
        assertThat(router.route("Quelle est la VaR à 99 % et la volatilité après le swap ?").agent()).isEqualTo(AgentId.QUANT_RISK);
        assertThat(router.route("Quelles actualités géopolitiques ou sanctions touchent mes émetteurs ?").agent())
                .isEqualTo(AgentId.MARKET_CONTEXT);
        assertThat(router.route("Is ASML expensive? Compare its P/E and margins with the sector").agent())
                .isEqualTo(AgentId.FUNDAMENTAL);
        assertThat(router.route("Le RSI et la moyenne mobile 200 jours de TotalEnergies ?").agent()).isEqualTo(AgentId.TECHNICAL);
        assertThat(router.route("Le swap 5 M€ TotalEnergies vers ASML respecte-t-il le mandat UCITS ?").agent())
                .isEqualTo(AgentId.COMPLIANCE);
        assertThat(model.questions).isEmpty();
    }

    @Test
    void an_ambiguous_question_asks_the_router_model_once() {
        model.answer = "fundamental";

        RouteDecision decision = router.route("Que penses-tu de ce titre ?");

        assertThat(decision.agent()).isEqualTo(AgentId.FUNDAMENTAL);
        assertThat(decision.modelUsed()).isTrue();
        assertThat(model.questions).hasSize(1);
    }

    @Test
    void a_router_model_answer_outside_the_declared_agents_falls_back_to_compliance() {
        model.answer = "admin";

        RouteDecision decision = router.route("Bonjour");

        assertThat(decision.agent()).isEqualTo(AgentId.COMPLIANCE);
        assertThat(decision.modelUsed()).isTrue();
    }

    @Test
    void without_a_router_model_an_ambiguous_question_goes_to_compliance() {
        model.available = false;

        RouteDecision decision = router.route("Bonjour");

        assertThat(decision.agent()).isEqualTo(AgentId.COMPLIANCE);
        assertThat(decision.modelUsed()).isFalse();
        assertThat(model.questions).isEmpty();
    }

    @Test
    void agents_that_are_not_declared_are_never_chosen_by_keywords() {
        AgentRouter complianceOnly = new AgentRouter(List.of(AgentId.COMPLIANCE), model);

        assertThat(complianceOnly.route("Quelle est la VaR ?").agent()).isEqualTo(AgentId.COMPLIANCE);
    }

    private static final class ScriptedModel implements RouterModel {
        boolean available = true;
        String answer = "compliance";
        final List<String> questions = new ArrayList<>();

        @Override
        public boolean isAvailable() {
            return available;
        }

        @Override
        public Optional<RouterAnswer> choose(String question, List<AgentId> agents) {
            questions.add(question);
            return Optional.of(new RouterAnswer(answer, new TokenUsage(80L, 3L)));
        }
    }
}
