package com.amundi.foa.pretrade.application;

import static com.amundi.foa.pretrade.application.ApplicationFixture.PORTFOLIO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.amundi.foa.pretrade.application.port.in.OrderRequest;
import com.amundi.foa.pretrade.application.port.in.ScenarioComparison;
import com.amundi.foa.pretrade.application.port.in.ScenarioRequest;
import com.amundi.foa.pretrade.domain.compliance.MandateOverrides;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ScenarioComparisonServiceTest {

    private final ApplicationFixture fixture = new ApplicationFixture();

    private static OrderRequest order(String side, String instrument, String millions) {
        return new OrderRequest(side, instrument, new BigDecimal(millions).movePointRight(6), null);
    }

    private static ScenarioRequest scenario(String name, OrderRequest... orders) {
        return new ScenarioRequest(name, List.of(orders));
    }

    private final ScenarioRequest rotation = scenario("Rotation", order("SELL", "Charlie", "5"), order("BUY", "Bravo", "5"));

    @Test
    void the_baseline_and_each_scenario_are_returned_in_order_with_their_verdict() {
        ScenarioComparison comparison = fixture.scenarios.compare(PORTFOLIO,
                List.of(rotation, scenario("Coal", order("BUY", "Materials Fund", "10"))), MandateOverrides.none());

        assertThat(comparison.mandate()).isEqualTo("Test SRI mandate");
        assertThat(comparison.baseline().metrics().trackingErrorPercent()).isEqualByComparingTo("3.22");
        assertThat(comparison.scenarios()).extracting(outcome -> outcome.name()).containsExactly("Rotation", "Coal");
        assertThat(comparison.scenarios().get(0).report().isApproved()).isTrue();
        assertThat(comparison.scenarios().get(1).report().isApproved()).isFalse();
    }

    @Test
    void a_scenario_that_cannot_be_executed_does_not_stop_the_others() {
        ScenarioComparison comparison = fixture.scenarios.compare(PORTFOLIO, List.of(
                scenario("Too big", order("SELL", "Charlie", "50")),
                scenario("Unknown", order("BUY", "Nonexistent Corp", "1")),
                rotation), MandateOverrides.none());

        assertThat(comparison.scenarios().get(0).failure()).isNotBlank();
        assertThat(comparison.scenarios().get(1).failure()).containsIgnoringCase("nonexistent");
        assertThat(comparison.scenarios().get(2).isFailure()).isFalse();
    }

    @Test
    void zero_or_more_than_four_scenarios_are_refused() {
        assertThatThrownBy(() -> fixture.scenarios.compare(PORTFOLIO, List.of(), MandateOverrides.none()))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> fixture.scenarios.compare(PORTFOLIO, java.util.Collections.nCopies(5, rotation), MandateOverrides.none()))
                .isInstanceOf(InvalidRequestException.class).hasMessageContaining("4");
    }

    @Test
    void a_blank_name_becomes_scenario_n_and_a_long_name_is_cut() {
        ScenarioComparison comparison = fixture.scenarios.compare(PORTFOLIO, List.of(
                scenario("Rotation", order("BUY", "Alpha", "1")),
                scenario("  ", order("BUY", "Alpha", "1")),
                scenario("x".repeat(100), order("BUY", "Alpha", "1"))), MandateOverrides.none());

        assertThat(comparison.scenarios().get(1).name()).isEqualTo("Scenario 2");
        assertThat(comparison.scenarios().get(2).name()).hasSize(40);
    }

    @Test
    void overrides_change_the_verdicts_of_the_baseline_and_of_every_scenario() {
        ScenarioRequest smallBuy = scenario("Small buy", order("BUY", "Alpha", "1"));
        MandateOverrides stricter = MandateOverrides.of(Map.of("issuerLimit", new BigDecimal("35")));

        ScenarioComparison real = fixture.scenarios.compare(PORTFOLIO, List.of(smallBuy), MandateOverrides.none());
        ScenarioComparison sandbox = fixture.scenarios.compare(PORTFOLIO, List.of(smallBuy), stricter);

        assertThat(real.baseline().report().isApproved()).isTrue();
        assertThat(real.scenarios().get(0).report().isApproved()).isTrue();
        assertThat(sandbox.baseline().report().isApproved()).isFalse();
        assertThat(sandbox.scenarios().get(0).report().isApproved()).isFalse();
    }
}
