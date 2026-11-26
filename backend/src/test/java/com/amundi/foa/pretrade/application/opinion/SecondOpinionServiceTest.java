package com.amundi.foa.pretrade.application.opinion;

import com.amundi.foa.pretrade.application.port.in.SecondOpinionUseCase;
import com.amundi.foa.pretrade.domain.model.InstrumentId;
import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.model.ProposedOrder;
import com.amundi.foa.pretrade.domain.opinion.OpinionThresholds;
import com.amundi.foa.pretrade.domain.opinion.OpinionWeights;
import com.amundi.foa.pretrade.domain.opinion.SecondOpinion;
import com.amundi.foa.pretrade.infrastructure.PreTradeCopilotApplication;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(classes = PreTradeCopilotApplication.class, properties = {
        "market.live-enabled=false", "spring.ai.anthropic.api-key=not-configured",
        "spring.ai.mcp.server.enabled=false", "copilot.audit.url=jdbc:h2:mem:opinion-tests;DB_CLOSE_DELAY=-1"
})
class SecondOpinionServiceTest {

    @Autowired
    private SecondOpinionUseCase service;

    @Autowired
    private ObjectMapper json;

    @Test
    void opposite_reallocations_change_the_actual_layer_scores() {
        SecondOpinion towardTechnology = evaluate(List.of(
                ProposedOrder.sell(InstrumentId.of("TTE.PA"), Money.millions("5")),
                ProposedOrder.buy(InstrumentId.of("ASML.AS"), Money.millions("5"))), OpinionMode.FAST);
        SecondOpinion towardEnergy = evaluate(List.of(
                ProposedOrder.sell(InstrumentId.of("ASML.AS"), Money.millions("5")),
                ProposedOrder.buy(InstrumentId.of("TTE.PA"), Money.millions("5"))), OpinionMode.FAST);

        assertThat(towardTechnology.layers()).extracting(layer -> layer.rawScore())
                .isNotEqualTo(towardEnergy.layers().stream().map(layer -> layer.rawScore()).toList());
    }

    @Test
    void baseline_layers_report_real_metrics_and_demo_provenance() {
        JsonNode opinion = json.valueToTree(evaluate(List.of(), OpinionMode.FAST));

        assertThat(opinion.path("layers")).hasSize(4);
        for (JsonNode layer : opinion.path("layers")) {
            assertThat(layer.path("metrics").isObject()).isTrue();
            assertThat(layer.path("metrics").size()).isPositive();
            assertThat(layer.path("sources").isArray()).isTrue();
            assertThat(layer.path("sources").size()).isPositive();
            assertThat(layer.path("dataQuality").asText()).isEqualTo("DEMO");
            for (JsonNode source : layer.path("sources")) {
                assertThat(source.path("provider").asText()).isEqualTo("demo");
                assertThat(source.path("freshness").asText()).isEqualTo("DEMO");
                assertThat(source.path("asOf").asText()).isNotBlank();
                assertThat(source.path("instrumentId").asText()).isNotBlank();
            }
        }
        assertThat(opinion.path("rationale").asText()).contains("Aide à la décision");
        assertThat(opinion.path("rationale").asText()).doesNotContain("VaR 95% at 1.42%", "forward P/E 15.4x", "70% of holdings");
    }

    @Test
    void offline_modes_report_their_actual_zero_model_usage_and_distinct_limits() {
        JsonNode fast = json.valueToTree(evaluate(List.of(), OpinionMode.FAST));
        JsonNode deep = json.valueToTree(evaluate(List.of(), OpinionMode.DEEP));

        assertThat(fast.path("trace").path("maxModelCalls").asInt()).isEqualTo(6);
        assertThat(fast.path("trace").path("maxInputTokens").asInt()).isEqualTo(40000);
        assertThat(deep.path("trace").path("maxModelCalls").asInt()).isEqualTo(12);
        assertThat(deep.path("trace").path("maxInputTokens").asInt()).isEqualTo(120000);
        for (JsonNode opinion : List.of(fast, deep)) {
            assertThat(opinion.path("trace").path("modelCalls").asInt(-1)).isZero();
            assertThat(opinion.path("trace").path("inputTokens").asInt(-1)).isZero();
            assertThat(opinion.path("trace").path("outcome").asText()).isEqualTo("OFFLINE");
        }
    }

    @Test
    void opinion_reference_and_input_hash_are_server_generated() {
        JsonNode baseline = json.valueToTree(evaluate(List.of(), OpinionMode.FAST));
        JsonNode repeated = json.valueToTree(evaluate(List.of(), OpinionMode.FAST));
        JsonNode changed = json.valueToTree(evaluate(List.of(
                ProposedOrder.sell(InstrumentId.of("TTE.PA"), Money.millions("1"))), OpinionMode.FAST));

        assertThat(baseline.path("opinionId").asText()).isNotBlank();
        assertThat(repeated.path("opinionId").asText()).isNotEqualTo(baseline.path("opinionId").asText());
        assertThat(baseline.path("inputHash").asText()).matches("[a-f0-9]{64}");
        assertThat(changed.path("inputHash").asText()).isNotEqualTo(baseline.path("inputHash").asText());
    }

    @Test
    void an_order_for_an_unknown_instrument_is_not_given_an_opinion() {
        assertThatThrownBy(() -> evaluate(List.of(
                ProposedOrder.buy(InstrumentId.of("DOES-NOT-EXIST"), Money.millions("1"))), OpinionMode.FAST))
                .isInstanceOf(RuntimeException.class);
    }

    private SecondOpinion evaluate(List<ProposedOrder> orders, OpinionMode mode) {
        return service.evaluate("AMUNDI-EUR-ISR", orders, OpinionWeights.DEFAULT, OpinionThresholds.DEFAULT, mode);
    }
}
