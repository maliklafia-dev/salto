package com.amundi.foa.pretrade.domain;

import static com.amundi.foa.pretrade.domain.MarketFixture.ALPHA;
import static com.amundi.foa.pretrade.domain.MarketFixture.BRAVO;
import static com.amundi.foa.pretrade.domain.MarketFixture.CHARLIE;
import static com.amundi.foa.pretrade.domain.MarketFixture.DELTA;
import static com.amundi.foa.pretrade.domain.MarketFixture.benchmark;
import static com.amundi.foa.pretrade.domain.MarketFixture.portfolio;
import static com.amundi.foa.pretrade.domain.MarketFixture.referencePortfolio;
import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.domain.compliance.ComplianceContext;
import com.amundi.foa.pretrade.domain.compliance.ComplianceEngine;
import com.amundi.foa.pretrade.domain.compliance.LargeExposuresRule;
import com.amundi.foa.pretrade.domain.compliance.RuleResult;
import com.amundi.foa.pretrade.domain.lookthrough.LookThroughEngine;
import com.amundi.foa.pretrade.domain.model.Portfolio;
import com.amundi.foa.pretrade.domain.model.Weight;
import com.amundi.foa.pretrade.domain.port.InstrumentCatalog;
import org.junit.jupiter.api.Test;

class LargeExposuresRuleTest {

    private final InstrumentCatalog catalog = MarketFixture.catalog();
    private final ComplianceEngine engine = new ComplianceEngine(new LookThroughEngine(catalog), catalog);
    private final LargeExposuresRule rule = new LargeExposuresRule(Weight.ofPercent("5"), Weight.ofPercent("40"));

    private RuleResult evaluate(Portfolio portfolio) {
        ComplianceContext context = engine.contextOf(portfolio, benchmark());
        return rule.evaluate(context);
    }

    @Test
    void issuers_above_the_threshold_adding_up_beyond_the_aggregate_limit_are_rejected_and_named() {
        RuleResult result = evaluate(referencePortfolio());

        assertThat(result.code()).isEqualTo("LARGE_EXPOSURES");
        assertThat(result.passed()).isFalse();
        assertThat(result.justification()).contains("Alpha").contains("Charlie").contains("Delta").contains("90.00%");
    }

    @Test
    void large_exposures_within_the_aggregate_limit_are_approved() {
        RuleResult result = evaluate(portfolio("60", ALPHA, "10", CHARLIE, "10", DELTA, "10", BRAVO, "10"));

        assertThat(result.passed()).isTrue();
        assertThat(result.justification()).contains("40.00%");
    }

    @Test
    void one_more_million_in_a_large_exposure_pushes_the_total_over_the_limit() {
        RuleResult result = evaluate(portfolio("59", ALPHA, "11", CHARLIE, "10", DELTA, "10", BRAVO, "10"));

        assertThat(result.passed()).isFalse();
        assertThat(result.justification()).contains("41.00%");
    }

    @Test
    void issuers_at_or_below_the_threshold_do_not_count() {
        RuleResult result = evaluate(portfolio("80", ALPHA, "5", CHARLIE, "5", DELTA, "5", BRAVO, "5"));

        assertThat(result.passed()).isTrue();
        assertThat(result.justification()).contains("0.00%");
    }

    @Test
    void the_aggregate_limit_is_an_editable_parameter_that_changes_the_verdict() {
        var parameter = rule.parameters().get(0);
        assertThat(parameter.key()).isEqualTo("largeExposureAggregate");
        assertThat(parameter.value()).isEqualByComparingTo("40");

        LargeExposuresRule looser = (LargeExposuresRule) rule.withParameters(
                java.util.Map.of("largeExposureAggregate", new java.math.BigDecimal("95")));

        assertThat(looser.evaluate(engine.contextOf(referencePortfolio(), benchmark())).passed()).isTrue();
    }

    @Test
    void the_gauge_reports_the_aggregate_against_its_limit() {
        var gauge = rule.gauge(engine.contextOf(referencePortfolio(), benchmark())).orElseThrow();

        assertThat(gauge.code()).isEqualTo("LARGE_EXPOSURES");
        assertThat(gauge.current()).isEqualByComparingTo("90.00");
        assertThat(gauge.limit()).isEqualByComparingTo("40");
        assertThat(gauge.status().name()).isEqualTo("BREACH");
    }
}
