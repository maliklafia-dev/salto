package com.amundi.foa.pretrade.domain.opinion;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SecondOpinionScoringTest {

    private final Instant now = Instant.parse("2026-11-01T12:00:00Z");

    @Test
    void non_finite_weights_are_rejected_in_every_layer() {
        for (int index = 0; index < 4; index++) {
            double[] weights = {35, 25, 25, 15};
            weights[index] = Double.NaN;
            assertThatThrownBy(() -> new OpinionWeights(weights[0], weights[1], weights[2], weights[3]))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void non_finite_thresholds_are_rejected() {
        assertThatThrownBy(() -> new OpinionThresholds(Double.NaN, 40))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new OpinionThresholds(65, Double.NaN))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void scores_outside_the_finite_percentage_range_are_rejected() {
        for (double invalid : new double[] {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, -0.01, 100.01}) {
            assertThatThrownBy(() -> SecondOpinion.compute(invalid, "risk", 50, "news", 50, "fundamentals",
                    50, "technicals", OpinionWeights.DEFAULT, OpinionThresholds.DEFAULT, "Decision support", now))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void invalid_scores_cannot_be_classified_as_caution() {
        for (double invalid : new double[] {Double.NaN, Double.POSITIVE_INFINITY, -1, 101}) {
            assertThatThrownBy(() -> OpinionThresholds.DEFAULT.signalFor(invalid))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void deterministic_score_is_weighted_sum_of_four_layers_mapped_to_signals() {
        // Given raw layer scores (0-100)
        double quantRiskRaw = 80.0;
        double newsRaw = 60.0;
        double fundamentalsRaw = 70.0;
        double technicalsRaw = 90.0;

        // Default weights: 35% quant, 25% news, 25% fundamentals, 15% technicals
        // Expected overall = 0.35*80 + 0.25*60 + 0.25*70 + 0.15*90 = 28 + 15 + 17.5 + 13.5 = 74.0
        // Expected signal for 74.0 >= 65 is FAVORABLE
        SecondOpinion opinion = SecondOpinion.compute(
                quantRiskRaw, "Low VaR impact, stable beta",
                newsRaw, "Neutral to positive macro coverage",
                fundamentalsRaw, "Valuation inline with sector medians",
                technicalsRaw, "Strong upward momentum above SMA50",
                OpinionWeights.DEFAULT,
                OpinionThresholds.DEFAULT,
                "Strong overall profile across all layers",
                now
        );

        assertThat(opinion.overallScore()).isEqualTo(74.0);
        assertThat(opinion.signal()).isEqualTo(OpinionSignal.FAVORABLE);
        assertThat(opinion.layers()).hasSize(4);

        LayerScore quant = opinion.layers().stream().filter(l -> l.layer() == OpinionLayer.QUANT_RISK).findFirst().orElseThrow();
        assertThat(quant.rawScore()).isEqualTo(80.0);
        assertThat(quant.weight()).isEqualTo(35.0);
        assertThat(quant.weightedContribution()).isEqualTo(28.0);
    }

    @Test
    void custom_weights_and_thresholds_recompute_score_and_signals_correctly() {
        OpinionWeights customWeights = new OpinionWeights(50.0, 20.0, 20.0, 10.0);
        OpinionThresholds customThresholds = new OpinionThresholds(80.0, 50.0);

        // Raw scores: quant=60, news=40, fund=40, tech=50
        // Overall = 0.50*60 + 0.20*40 + 0.20*40 + 0.10*50 = 30 + 8 + 8 + 5 = 51.0
        // With thresholds (80, 50): 51.0 is between 50 and 80 -> CAUTION
        SecondOpinion cautionOpinion = SecondOpinion.compute(
                60.0, "Moderate risk",
                40.0, "Subdued news sentiment",
                40.0, "Slight valuation headwind",
                50.0, "RSI neutral",
                customWeights,
                customThresholds,
                "Caution advised under risk-weighted model",
                now
        );

        assertThat(cautionOpinion.overallScore()).isEqualTo(51.0);
        assertThat(cautionOpinion.signal()).isEqualTo(OpinionSignal.CAUTION);
    }

    @Test
    void invalid_weights_summing_differently_from_100_or_negative_are_rejected() {
        assertThatThrownBy(() -> new OpinionWeights(30.0, 30.0, 30.0, 0.0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("sum to 100");

        assertThatThrownBy(() -> new OpinionWeights(-10.0, 50.0, 40.0, 20.0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("non-negative");
    }
}
