package com.amundi.foa.pretrade.domain.risk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

/**
 * Reference values computed independently with NumPy 2.5 (np.std ddof=1, np.quantile linear, np.cov, np.corrcoef).
 */
class RiskStatisticsTest {

    static final double[] PORTFOLIO = {0.000415, 0.003985, -0.002890, -0.010287, -0.005056, -0.011500, 0.001122, 0.016483,
            -0.005506, -0.007046, 0.006278, 0.004683, 0.001665, -0.010766, 0.000049, 0.008744, -0.015731, -0.005091, -0.022415,
            -0.015074, -0.021701, -0.002421, -0.014809, 0.003655, 0.002281, -0.001843, -0.029801, -0.006064, -0.000182, 0.001760,
            -0.017962, -0.005333, -0.011342, -0.009306, 0.013131, -0.009290, 0.000010, 0.011013, -0.006603, -0.000940};
    static final double[] BENCHMARK = {0.000995, 0.003571, -0.009662, -0.007773, 0.004108, -0.018483, 0.006054, 0.013903,
            -0.008254, 0.006366, 0.009596, -0.003449, 0.001779, -0.005153, -0.001093, 0.011093, -0.012984, -0.000069, -0.009301,
            -0.016113, -0.016142, -0.004717, -0.011084, -0.004199, -0.001651, -0.002652, -0.018448, 0.002020, -0.008087, -0.003360,
            -0.010488, -0.016221, -0.011853, -0.008029, 0.018047, -0.003296, -0.001955, 0.006599, -0.006784, 0.008389};
    static final double[] OTHER_ASSET = {-0.008560, -0.006074, 0.007052, -0.002415, -0.003946, -0.022281, -0.000230, -0.008872,
            0.023323, 0.013062, -0.000483, 0.013368, -0.006797, 0.021043, -0.000108, 0.011668, -0.025818, 0.006934, -0.033764,
            -0.040707, -0.006090, -0.017999, 0.003281, 0.044895, -0.016634, -0.012479, 0.004108, 0.009860, -0.003528, -0.004119,
            0.014049, 0.010398, -0.020674, -0.001584, 0.000706, -0.021090, 0.005197, -0.017159, 0.019441, 0.003855};
    private static final double TOLERANCE = 1e-9;

    @Test
    void volatility_and_historical_var_and_cvar_match_the_reference() {
        assertThat(RiskStatistics.annualisedVolatility(PORTFOLIO)).isCloseTo(0.15634964069415802, within(TOLERANCE));
        assertThat(RiskStatistics.historicalVar(PORTFOLIO, 0.95)).isCloseTo(0.0217367, within(TOLERANCE));
        assertThat(RiskStatistics.historicalVar(PORTFOLIO, 0.99)).isCloseTo(0.02692046, within(TOLERANCE));
        assertThat(RiskStatistics.historicalCvar(PORTFOLIO, 0.95)).isCloseTo(0.026108, within(TOLERANCE));
        assertThat(RiskStatistics.historicalCvar(PORTFOLIO, 0.99)).isCloseTo(0.029801, within(TOLERANCE));
    }

    @Test
    void parametric_var_matches_the_reference_at_one_and_ten_days() {
        assertThat(RiskStatistics.parametricVar(PORTFOLIO, 0.95, 1)).isCloseTo(0.016200330475307407, within(TOLERANCE));
        assertThat(RiskStatistics.parametricVar(PORTFOLIO, 0.99, 1)).isCloseTo(0.02291243654904396, within(TOLERANCE));
        assertThat(RiskStatistics.parametricVar(PORTFOLIO, 0.99, 10)).isCloseTo(0.0724554862390672, within(TOLERANCE));
    }

    @Test
    void beta_correlation_and_maximum_drawdown_match_the_reference() {
        assertThat(RiskStatistics.beta(PORTFOLIO, BENCHMARK)).isCloseTo(0.8725320492393955, within(TOLERANCE));
        assertThat(RiskStatistics.correlation(PORTFOLIO, OTHER_ASSET)).isCloseTo(0.18442451916200805, within(TOLERANCE));
        assertThat(RiskStatistics.maxDrawdown(PORTFOLIO)).isCloseTo(0.17095168815649694, within(TOLERANCE));
    }

    @Test
    void a_rising_path_has_no_drawdown_and_a_constant_series_no_volatility() {
        assertThat(RiskStatistics.maxDrawdown(new double[] {0.01, 0.02, 0.0})).isEqualTo(0.0);
        assertThat(RiskStatistics.annualisedVolatility(new double[] {0.01, 0.01, 0.01})).isEqualTo(0.0);
    }
}
