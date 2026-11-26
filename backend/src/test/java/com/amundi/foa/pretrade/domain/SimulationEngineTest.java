package com.amundi.foa.pretrade.domain;

import static com.amundi.foa.pretrade.domain.MarketFixture.ALPHA;
import static com.amundi.foa.pretrade.domain.MarketFixture.BRAVO;
import static com.amundi.foa.pretrade.domain.MarketFixture.CHARLIE;
import static com.amundi.foa.pretrade.domain.MarketFixture.DELTA;
import static com.amundi.foa.pretrade.domain.MarketFixture.benchmark;
import static com.amundi.foa.pretrade.domain.MarketFixture.portfolio;
import static com.amundi.foa.pretrade.domain.MarketFixture.referencePortfolio;
import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.domain.lookthrough.LookThroughEngine;
import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.model.Portfolio;
import com.amundi.foa.pretrade.domain.model.ProposedOrder;
import com.amundi.foa.pretrade.domain.port.InstrumentCatalog;
import com.amundi.foa.pretrade.domain.simulation.DriftLine;
import com.amundi.foa.pretrade.domain.simulation.RiskMetrics;
import com.amundi.foa.pretrade.domain.simulation.SectorCorrelationRiskModel;
import com.amundi.foa.pretrade.domain.simulation.SimulationEngine;
import com.amundi.foa.pretrade.domain.simulation.SimulationResult;
import java.util.List;
import org.junit.jupiter.api.Test;

class SimulationEngineTest {

    private final InstrumentCatalog catalog = MarketFixture.catalog();
    private final SimulationEngine engine = new SimulationEngine(
            new LookThroughEngine(catalog), catalog, SectorCorrelationRiskModel.standard());

    private final List<ProposedOrder> rotation = List.of(
            ProposedOrder.sell(CHARLIE, Money.millions("10")),
            ProposedOrder.buy(BRAVO, Money.millions("10")));

    @Test
    void simulation_builds_a_shadow_portfolio_without_touching_the_current_one() {
        Portfolio current = referencePortfolio();

        SimulationResult result = engine.simulate(current, benchmark(), rotation);

        assertThat(result.current()).isEqualTo(referencePortfolio());
        assertThat(result.shadow().marketValueOf(BRAVO)).isEqualTo(Money.millions("10"));
        assertThat(result.orders()).isEqualTo(rotation);
    }

    @Test
    void drift_reports_look_through_weights_before_and_after_against_the_benchmark() {
        SimulationResult result = engine.simulate(referencePortfolio(), benchmark(), rotation);

        DriftLine bravo = result.drift().stream().filter(line -> line.instrument().id().equals(BRAVO)).findFirst().orElseThrow();
        assertThat(bravo.portfolioBefore().percent()).isEqualByComparingTo("6.00");
        assertThat(bravo.portfolioAfter().percent()).isEqualByComparingTo("16.00");
        assertThat(bravo.benchmark().percent()).isEqualByComparingTo("20.00");
        assertThat(bravo.activeBefore().percent()).isEqualByComparingTo("-14.00");
        assertThat(bravo.activeAfter().percent()).isEqualByComparingTo("-4.00");
        assertThat(result.drift()).extracting(line -> line.instrument().id())
                .containsExactly(CHARLIE, BRAVO, ALPHA, DELTA);
    }

    @Test
    void tracking_error_and_active_share_are_computed_before_and_after() {
        SimulationResult result = engine.simulate(referencePortfolio(), benchmark(), rotation);

        assertThat(result.before().trackingErrorPercent()).isEqualByComparingTo("3.22");
        assertThat(result.before().activeSharePercent()).isEqualByComparingTo("9.00");
        assertThat(result.after().trackingErrorPercent()).isEqualByComparingTo("1.88");
        assertThat(result.after().activeSharePercent()).isEqualByComparingTo("5.00");
    }

    @Test
    void a_portfolio_replicating_the_benchmark_has_no_tracking_error() {
        Portfolio replica = portfolio("0", ALPHA, "40", BRAVO, "20", CHARLIE, "30", DELTA, "10");

        RiskMetrics metrics = engine.metrics(replica, benchmark());

        assertThat(metrics.trackingErrorPercent()).isEqualByComparingTo("0");
        assertThat(metrics.activeSharePercent()).isEqualByComparingTo("0");
    }
}
