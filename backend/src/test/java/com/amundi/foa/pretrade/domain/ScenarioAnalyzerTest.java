package com.amundi.foa.pretrade.domain;

import static com.amundi.foa.pretrade.domain.MarketFixture.BRAVO;
import static com.amundi.foa.pretrade.domain.MarketFixture.CHARLIE;
import static com.amundi.foa.pretrade.domain.MarketFixture.FUND_MAT;
import static com.amundi.foa.pretrade.domain.MarketFixture.benchmark;
import static com.amundi.foa.pretrade.domain.MarketFixture.referencePortfolio;
import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.domain.compliance.ComplianceEngine;
import com.amundi.foa.pretrade.domain.compliance.ExclusionRule;
import com.amundi.foa.pretrade.domain.compliance.InstrumentSpecifications;
import com.amundi.foa.pretrade.domain.compliance.IssuerConcentrationRule;
import com.amundi.foa.pretrade.domain.compliance.Mandate;
import com.amundi.foa.pretrade.domain.lookthrough.LookThroughEngine;
import com.amundi.foa.pretrade.domain.model.ControversialActivity;
import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.model.ProposedOrder;
import com.amundi.foa.pretrade.domain.model.Weight;
import com.amundi.foa.pretrade.domain.port.InstrumentCatalog;
import com.amundi.foa.pretrade.domain.scenario.ScenarioAnalyzer;
import com.amundi.foa.pretrade.domain.scenario.ScenarioOutcome;
import com.amundi.foa.pretrade.domain.simulation.SectorCorrelationRiskModel;
import com.amundi.foa.pretrade.domain.simulation.SimulationEngine;
import java.util.List;
import org.junit.jupiter.api.Test;

class ScenarioAnalyzerTest {

    private final InstrumentCatalog catalog = MarketFixture.catalog();
    private final LookThroughEngine lookThrough = new LookThroughEngine(catalog);
    private final SimulationEngine simulation = new SimulationEngine(lookThrough, catalog, SectorCorrelationRiskModel.standard());
    private final ScenarioAnalyzer analyzer = new ScenarioAnalyzer(simulation, new ComplianceEngine(lookThrough, catalog));
    private final Mandate mandate = new Mandate("Scenario mandate", List.of(
            new ExclusionRule("EXCLUSIONS", "No coal", InstrumentSpecifications.involvedIn(ControversialActivity.THERMAL_COAL)),
            new IssuerConcentrationRule(Weight.ofPercent("45"))));

    private ScenarioOutcome analyze(ProposedOrder... orders) {
        return analyzer.analyze("Scenario", referencePortfolio(), benchmark(), mandate, List.of(orders));
    }

    @Test
    void the_current_portfolio_is_summarised_with_zero_turnover() {
        ScenarioOutcome baseline = analyzer.baseline(referencePortfolio(), benchmark(), mandate);

        assertThat(baseline.isFailure()).isFalse();
        assertThat(baseline.name()).isEqualTo("Current portfolio");
        assertThat(baseline.metrics().trackingErrorPercent()).isEqualByComparingTo("3.22");
        assertThat(baseline.metrics().carbonIntensity()).isEqualByComparingTo("53.0");
        assertThat(baseline.metrics().largestIssuer()).isEqualTo("Alpha");
        assertThat(baseline.metrics().largestIssuerWeight().percent()).isEqualByComparingTo("40.00");
        assertThat(baseline.metrics().cashWeight().percent()).isEqualByComparingTo("10.00");
        assertThat(baseline.metrics().turnoverPercent()).isEqualByComparingTo("0");
        assertThat(baseline.report().isApproved()).isTrue();
    }

    @Test
    void a_scenario_reports_the_metrics_of_its_shadow_portfolio_and_the_mandate_verdict() {
        ScenarioOutcome outcome = analyze(ProposedOrder.sell(CHARLIE, Money.millions("5")),
                ProposedOrder.buy(BRAVO, Money.millions("5")));

        assertThat(outcome.isFailure()).isFalse();
        assertThat(outcome.report().isApproved()).isTrue();
        assertThat(outcome.metrics().carbonIntensity()).isEqualByComparingTo("63.8");
        assertThat(outcome.metrics().cashWeight().percent()).isEqualByComparingTo("10.00");
        assertThat(outcome.metrics().trackingErrorPercent())
                .isNotEqualByComparingTo(analyzer.baseline(referencePortfolio(), benchmark(), mandate).metrics().trackingErrorPercent());
    }

    @Test
    void turnover_is_half_of_the_gross_traded_amount_over_total_assets() {
        ScenarioOutcome outcome = analyze(ProposedOrder.sell(CHARLIE, Money.millions("5")),
                ProposedOrder.buy(BRAVO, Money.millions("5")));

        assertThat(outcome.metrics().turnoverPercent()).isEqualByComparingTo("5.00");
    }

    @Test
    void a_rejected_scenario_keeps_its_metrics_and_lists_the_violations() {
        ScenarioOutcome outcome = analyze(ProposedOrder.buy(FUND_MAT, Money.millions("10")));

        assertThat(outcome.isFailure()).isFalse();
        assertThat(outcome.report().isApproved()).isFalse();
        assertThat(outcome.report().violations()).extracting(result -> result.code()).containsExactly("EXCLUSIONS");
        assertThat(outcome.metrics().cashWeight().percent()).isEqualByComparingTo("0.00");
    }

    @Test
    void an_order_the_portfolio_cannot_execute_is_reported_as_a_failure_not_thrown() {
        ScenarioOutcome outcome = analyze(ProposedOrder.sell(CHARLIE, Money.millions("50")));

        assertThat(outcome.isFailure()).isTrue();
        assertThat(outcome.failure()).isNotBlank();
        assertThat(outcome.metrics()).isNull();
        assertThat(outcome.report()).isNull();
    }
}
