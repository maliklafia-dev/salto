package com.amundi.foa.pretrade.domain;

import static com.amundi.foa.pretrade.domain.MarketFixture.BRAVO;
import static com.amundi.foa.pretrade.domain.MarketFixture.CHARLIE;
import static com.amundi.foa.pretrade.domain.MarketFixture.FUND_MAT;
import static com.amundi.foa.pretrade.domain.MarketFixture.benchmark;
import static com.amundi.foa.pretrade.domain.MarketFixture.referencePortfolio;
import static com.amundi.foa.pretrade.domain.compliance.InstrumentSpecifications.domiciledIn;
import static com.amundi.foa.pretrade.domain.compliance.InstrumentSpecifications.involvedIn;
import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.domain.compliance.CarbonIntensityRule;
import com.amundi.foa.pretrade.domain.compliance.ComplianceEngine;
import com.amundi.foa.pretrade.domain.compliance.ComplianceReport;
import com.amundi.foa.pretrade.domain.compliance.ComplianceStatus;
import com.amundi.foa.pretrade.domain.compliance.ExclusionRule;
import com.amundi.foa.pretrade.domain.compliance.IssuerConcentrationRule;
import com.amundi.foa.pretrade.domain.compliance.Mandate;
import com.amundi.foa.pretrade.domain.compliance.RuleResult;
import com.amundi.foa.pretrade.domain.lookthrough.LookThroughEngine;
import com.amundi.foa.pretrade.domain.model.ControversialActivity;
import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.model.ProposedOrder;
import com.amundi.foa.pretrade.domain.model.Weight;
import com.amundi.foa.pretrade.domain.port.InstrumentCatalog;
import java.util.List;
import org.junit.jupiter.api.Test;

class ComplianceEngineTest {

    private final InstrumentCatalog catalog = MarketFixture.catalog();
    private final ComplianceEngine engine = new ComplianceEngine(new LookThroughEngine(catalog), catalog);
    private final Mandate mandate = new Mandate("Test SRI mandate", List.of(
            new ExclusionRule("EXCLUSIONS", "No coal, no Russia",
                    involvedIn(ControversialActivity.THERMAL_COAL).or(domiciledIn("RU"))),
            new IssuerConcentrationRule(Weight.ofPercent("45")),
            new CarbonIntensityRule()));

    @Test
    void a_reallocation_satisfying_every_rule_is_approved_with_one_result_per_rule() {
        ComplianceReport report = engine.check(
                referencePortfolio().apply(List.of(
                        ProposedOrder.sell(CHARLIE, Money.millions("5")),
                        ProposedOrder.buy(BRAVO, Money.millions("5")))),
                benchmark(), mandate);

        assertThat(report.status()).isEqualTo(ComplianceStatus.APPROVED);
        assertThat(report.isApproved()).isTrue();
        assertThat(report.results()).extracting(RuleResult::code)
                .containsExactly("EXCLUSIONS", "ISSUER_CONCENTRATION", "CARBON_INTENSITY");
        assertThat(report.results()).allSatisfy(result -> assertThat(result.justification()).isNotBlank());
        assertThat(report.mandate()).isEqualTo("Test SRI mandate");
    }

    @Test
    void a_single_violation_rejects_the_reallocation_and_is_listed() {
        ComplianceReport report = engine.check(
                referencePortfolio().apply(List.of(ProposedOrder.buy(FUND_MAT, Money.millions("10")))),
                benchmark(), mandate);

        assertThat(report.status()).isEqualTo(ComplianceStatus.REJECTED);
        assertThat(report.violations()).extracting(RuleResult::code).contains("EXCLUSIONS");
    }

    @Test
    void benchmark_carbon_intensity_is_computed_from_the_catalog() {
        assertThat(engine.benchmarkCarbonIntensity(benchmark())).isEqualByComparingTo("75.5");
    }
}
