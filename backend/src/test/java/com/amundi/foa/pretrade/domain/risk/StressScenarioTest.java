package com.amundi.foa.pretrade.domain.risk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.amundi.foa.pretrade.domain.model.Sector;
import java.util.Map;
import org.junit.jupiter.api.Test;

class StressScenarioTest {

    private final Map<Sector, Double> fund = Map.of(Sector.ENERGY, 0.12, Sector.INFORMATION_TECHNOLOGY, 0.20,
            Sector.FINANCIALS, 0.18, Sector.UTILITIES, 0.05);

    @Test
    void the_loss_of_each_scenario_is_the_sum_of_sector_weights_times_shocks() {
        for (StressScenario scenario : StressScenario.values()) {
            double expected = 0.12 * scenario.shock(Sector.ENERGY) + 0.20 * scenario.shock(Sector.INFORMATION_TECHNOLOGY)
                    + 0.18 * scenario.shock(Sector.FINANCIALS) + 0.05 * scenario.shock(Sector.UTILITIES);
            assertThat(scenario.loss(fund)).isCloseTo(expected, within(1e-12));
        }
    }

    @Test
    void the_documented_shocks_are_applied() {
        assertThat(StressScenario.OIL_UP_30PCT.shock(Sector.ENERGY)).isEqualTo(0.12);
        assertThat(StressScenario.EQUITIES_DOWN_20PCT.shock(Sector.FINANCIALS)).isEqualTo(-0.20);
        assertThat(StressScenario.RATES_UP_100BP.shock(Sector.FINANCIALS)).isEqualTo(0.03);
        assertThat(StressScenario.EUROPEAN_ENERGY_SHOCK.shock(Sector.UTILITIES)).isEqualTo(-0.10);
        assertThat(StressScenario.EQUITIES_DOWN_20PCT.loss(fund)).isCloseTo(-0.20 * 0.55, within(1e-12));
    }
}
