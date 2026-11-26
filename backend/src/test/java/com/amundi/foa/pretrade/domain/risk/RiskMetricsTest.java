package com.amundi.foa.pretrade.domain.risk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.amundi.foa.pretrade.domain.model.Sector;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RiskMetricsTest {

    @Test
    void ten_day_parametric_var_at_95_percent_matches_the_reference() {
        assertThat(RiskStatistics.parametricVar(RiskStatisticsTest.PORTFOLIO, 0.95, 10)).isCloseTo(0.051229943149409575, within(1e-9));
    }

    @Test
    void figures_are_rounded_once_to_six_decimals_at_the_output() {
        RiskMetrics metrics = RiskMetrics.compute(RiskStatisticsTest.PORTFOLIO, RiskStatisticsTest.BENCHMARK, Map.of(Sector.ENERGY, 0.5));

        assertThat(metrics.volatility()).isEqualTo(0.156350);
        assertThat(metrics.parametricVar99TenDays()).isEqualTo(0.072455);
        assertThat(metrics.beta()).isEqualTo(0.872532);
        assertThat(metrics.stressLosses().get(StressScenario.OIL_UP_30PCT)).isEqualTo(0.06);
    }
}
