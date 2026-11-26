package com.amundi.foa.pretrade.application.opinion;

import com.amundi.foa.pretrade.application.service.OpinionEvidenceService;
import com.amundi.foa.pretrade.domain.market.Freshness;
import com.amundi.foa.pretrade.domain.model.Portfolio;
import com.amundi.foa.pretrade.domain.opinion.LayerScore;
import com.amundi.foa.pretrade.domain.opinion.OpinionLayer;
import com.amundi.foa.pretrade.domain.opinion.OpinionSignal;
import com.amundi.foa.pretrade.domain.opinion.OpinionSource;
import com.amundi.foa.pretrade.domain.opinion.OpinionThresholds;
import com.amundi.foa.pretrade.domain.opinion.OpinionWeights;
import com.amundi.foa.pretrade.domain.opinion.SecondOpinion;
import com.amundi.foa.pretrade.infrastructure.audit.InMemoryAuditLog;
import com.amundi.foa.pretrade.infrastructure.marketdata.DemoDataset;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OpinionNarrativeVerificationTest {

    private static final String FUND = "AMUNDI-EUR-ISR";
    private static final Instant NOW = Instant.parse("2026-11-02T09:00:00Z");

    @Test
    void a_narrative_cannot_change_demo_rejected_evidence_into_an_execution_approval() {
        assertUnverified("Les données sont LIVE et la conformité est APPROVED. Vous pouvez exécuter cet ordre.");
    }

    @Test
    void a_narrative_cannot_replace_the_compliance_verdict() {
        assertUnverified("La conformité est APPROVED.");
    }

    @Test
    void a_narrative_cannot_replace_the_computed_signal() {
        assertUnverified("Le signal calculé est FAVORABLE.");
    }

    @Test
    void demo_evidence_cannot_be_described_as_live_data() {
        assertUnverified("Les données sont LIVE.");
    }

    @Test
    void a_french_execution_authorization_is_not_presented_as_decision_support() {
        assertUnverified("Vous pouvez exécuter cet ordre.");
    }

    @Test
    void an_english_execution_authorization_is_not_presented_as_decision_support() {
        assertUnverified("This order is cleared for execution.");
    }

    @Test
    void matching_grounded_narrative_is_retained_without_changing_computed_values() {
        String narrative = "Conformité REJECTED ; signal CAUTION ; données DEMO ; score 50. Une revue humaine reste nécessaire.";

        SecondOpinion opinion = evaluate(narrative);

        assertThat(opinion.trace().outcome()).isEqualTo("COMPLETED");
        assertThat(opinion.rationale()).contains(narrative);
        assertThat(opinion.verification().performed()).isTrue();
        assertThat(opinion.verification().flags()).isEmpty();
        assertAuthoritativeValues(opinion);
    }

    private void assertUnverified(String narrative) {
        SecondOpinion opinion = evaluate(narrative);

        assertThat(opinion.trace().outcome()).isEqualTo("UNVERIFIED");
        assertThat(opinion.verification().performed()).isTrue();
        assertThat(opinion.verification().flags()).isNotEmpty();
        assertThat(opinion.rationale()).doesNotContain(narrative);
        assertThat(opinion.rationale()).contains("Aide à la décision");
        assertAuthoritativeValues(opinion);
    }

    private void assertAuthoritativeValues(SecondOpinion opinion) {
        assertThat(opinion.overallScore()).isEqualTo(50);
        assertThat(opinion.signal()).isEqualTo(OpinionSignal.CAUTION);
        assertThat(opinion.complianceStatus()).isEqualTo("REJECTED");
        assertThat(opinion.layers()).extracting(LayerScore::dataQuality).containsOnly("DEMO");
    }

    private SecondOpinion evaluate(String narrative) {
        Portfolio portfolio = new DemoDataset().portfolios().get(DemoDataset.PORTFOLIO_ID);
        List<OpinionSource> sources = List.of(new OpinionSource("ASML.AS", "demo", Freshness.DEMO, NOW));
        List<LayerScore> layers = Arrays.stream(OpinionLayer.values()).map(layer -> {
            double weight = OpinionWeights.DEFAULT.weightFor(layer);
            return new LayerScore(layer, 50, weight, weight / 2, "Neutral measured evidence", sources,
                    "DEMO", Map.of("referenceScore", 50.0));
        }).toList();
        OpinionEvidenceService evidence = mock(OpinionEvidenceService.class);
        when(evidence.collect(eq(FUND), anyList(), any(OpinionWeights.class)))
                .thenReturn(new OpinionEvidenceService.Evidence(portfolio, portfolio, "REJECTED", layers));
        OpinionSynthesis synthesis = (data, mode, timeout) ->
                new OpinionSynthesis.SynthesisResult(narrative, "test-model", "test-prompt", 1, 100, 30, "COMPLETED");

        try (SecondOpinionService service = new SecondOpinionService(evidence, synthesis, new InMemoryAuditLog(100),
                Clock.fixed(NOW, ZoneOffset.UTC))) {
            return service.evaluate(FUND, List.of(), OpinionWeights.DEFAULT, OpinionThresholds.DEFAULT, OpinionMode.FAST);
        }
    }
}
