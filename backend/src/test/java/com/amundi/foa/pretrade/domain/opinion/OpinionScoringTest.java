package com.amundi.foa.pretrade.domain.opinion;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OpinionScoringTest {

    @Test
    void relative_risk_changes_match_independent_reference_scores() {
        double[] before = {0.2, 0.02, 0.03, 0.1};

        assertThat(OpinionScoring.quantitative(before, new double[] {0.2, 0.02, 0.03, 0.1})).isEqualTo(50);
        assertThat(OpinionScoring.quantitative(before, new double[] {0.1, 0.01, 0.015, 0.05})).isEqualTo(75);
        assertThat(OpinionScoring.quantitative(before, new double[] {0.4, 0.04, 0.06, 0.2})).isZero();
    }

    @Test
    void news_and_valuation_scores_match_reference_values() {
        assertThat(OpinionScoring.news(2)).isEqualTo(60);
        assertThat(OpinionScoring.fundamental(20, 25)).isEqualTo(60);
    }

    @Test
    void technical_components_match_the_independent_mean_rounded_to_two_decimals() {
        // Trend 75, momentum 75 and RSI 80 give 230 / 3 = 76.666... before rounding.
        assertThat(OpinionScoring.technical(110.0, 100.0, 60.0, 0.1)).isEqualTo(76.67);
    }

    @Test
    void missing_technical_components_return_a_neutral_score() {
        assertThat(OpinionScoring.technical(null, null, null, null)).isEqualTo(50);
    }
}
