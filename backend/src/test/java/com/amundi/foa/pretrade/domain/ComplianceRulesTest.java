package com.amundi.foa.pretrade.domain;

import static com.amundi.foa.pretrade.domain.MarketFixture.COALCO;
import static com.amundi.foa.pretrade.domain.MarketFixture.FUND_MAT;
import static com.amundi.foa.pretrade.domain.MarketFixture.RUSCO;
import static com.amundi.foa.pretrade.domain.MarketFixture.benchmark;
import static com.amundi.foa.pretrade.domain.MarketFixture.referencePortfolio;
import static com.amundi.foa.pretrade.domain.compliance.InstrumentSpecifications.domiciledIn;
import static com.amundi.foa.pretrade.domain.compliance.InstrumentSpecifications.involvedIn;
import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.domain.compliance.CarbonIntensityRule;
import com.amundi.foa.pretrade.domain.compliance.ComplianceContext;
import com.amundi.foa.pretrade.domain.compliance.ExclusionRule;
import com.amundi.foa.pretrade.domain.compliance.IssuerConcentrationRule;
import com.amundi.foa.pretrade.domain.compliance.RuleResult;
import com.amundi.foa.pretrade.domain.lookthrough.LookThroughEngine;
import com.amundi.foa.pretrade.domain.model.ControversialActivity;
import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.model.Portfolio;
import com.amundi.foa.pretrade.domain.model.ProposedOrder;
import com.amundi.foa.pretrade.domain.model.Weight;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class ComplianceRulesTest {

    private static final BigDecimal BENCHMARK_CARBON = new BigDecimal("75.5");

    private final LookThroughEngine lookThrough = new LookThroughEngine(MarketFixture.catalog());
    private final ExclusionRule exclusions = new ExclusionRule("EXCLUSIONS", "No coal, no Russia",
            involvedIn(ControversialActivity.THERMAL_COAL).or(domiciledIn("RU")));

    private ComplianceContext contextOf(Portfolio portfolio) {
        return new ComplianceContext(portfolio, lookThrough.decompose(portfolio), BENCHMARK_CARBON);
    }

    private Portfolio after(ProposedOrder... orders) {
        return referencePortfolio().apply(List.of(orders));
    }

    @Test
    void exclusion_rule_passes_when_no_excluded_instrument_is_held() {
        RuleResult result = exclusions.evaluate(contextOf(referencePortfolio()));

        assertThat(result.passed()).isTrue();
        assertThat(result.code()).isEqualTo("EXCLUSIONS");
    }

    @Test
    void exclusion_rule_rejects_a_direct_russian_holding_and_names_it() {
        RuleResult result = exclusions.evaluate(contextOf(after(ProposedOrder.buy(RUSCO, Money.millions("1")))));

        assertThat(result.passed()).isFalse();
        assertThat(result.justification()).contains("Rusco SA").contains("1.00%");
    }

    @Test
    void exclusion_rule_sees_coal_hidden_inside_a_fund() {
        RuleResult result = exclusions.evaluate(contextOf(after(ProposedOrder.buy(FUND_MAT, Money.millions("5")))));

        assertThat(result.passed()).isFalse();
        assertThat(result.justification()).contains("Coalco SA").contains("Materials Fund").contains("2.00%");
    }

    @Test
    void concentration_rule_counts_look_through_weight_per_issuer() {
        IssuerConcentrationRule tight = new IssuerConcentrationRule(Weight.ofPercent("35"));
        IssuerConcentrationRule loose = new IssuerConcentrationRule(Weight.ofPercent("45"));

        RuleResult rejected = tight.evaluate(contextOf(referencePortfolio()));
        RuleResult approved = loose.evaluate(contextOf(referencePortfolio()));

        assertThat(rejected.passed()).isFalse();
        assertThat(rejected.justification()).contains("Alpha").contains("40.00%").contains("35.00%");
        assertThat(approved.passed()).isTrue();
        assertThat(approved.justification()).contains("Alpha").contains("40.00%");
    }

    @Test
    void carbon_rule_compares_weighted_intensity_with_the_benchmark() {
        CarbonIntensityRule rule = new CarbonIntensityRule();

        ComplianceContext current = contextOf(referencePortfolio());
        ComplianceContext withCoal = contextOf(after(ProposedOrder.buy(COALCO, Money.millions("10"))));

        assertThat(current.carbonIntensity()).isEqualByComparingTo("53.0");
        assertThat(rule.evaluate(current).passed()).isTrue();
        assertThat(withCoal.carbonIntensity()).isEqualByComparingTo("127.7");
        assertThat(rule.evaluate(withCoal).passed()).isFalse();
        assertThat(rule.evaluate(withCoal).justification()).contains("127.7").contains("75.5");
    }
}
