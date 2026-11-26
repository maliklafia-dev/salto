package com.amundi.foa.pretrade.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.application.port.in.OrderRequest;
import com.amundi.foa.pretrade.application.port.in.PortfolioOverview;
import com.amundi.foa.pretrade.domain.compliance.ComplianceReport;
import com.amundi.foa.pretrade.domain.compliance.MandateOverrides;
import com.amundi.foa.pretrade.domain.compliance.RuleResult;
import com.amundi.foa.pretrade.domain.model.Portfolio;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class DemoUniverseTest {

    private static final String ISR = "AMUNDI-EUR-ISR";
    private static final String CORE = "AMUNDI-EUR-CORE";
    private static final String WORLD = "AMUNDI-WLD-CLIMATE";

    private final DemoWiring wiring = new DemoWiring();

    private static OrderRequest buy(String instrument, String millions) {
        return new OrderRequest("BUY", instrument, new BigDecimal(millions).movePointRight(6), null);
    }

    @Test
    void the_demo_holds_three_funds_of_about_one_hundred_million_each() {
        List<Portfolio> funds = wiring.marketData.findAll();

        assertThat(funds).extracting(fund -> fund.id().value()).containsExactly(ISR, CORE, WORLD);
        assertThat(funds).allSatisfy(fund -> assertThat(fund.totalValue().amount()).isEqualByComparingTo("100000000"));
    }

    @Test
    void every_fund_is_compliant_with_its_own_mandate_today() {
        for (String id : List.of(ISR, CORE, WORLD)) {
            PortfolioOverview overview = wiring.queries.overview(id);
            ComplianceReport report = wiring.compliance.check(overview.portfolio(), overview.benchmark(),
                    wiring.marketData.findByPortfolio(overview.portfolio().id()).orElseThrow());

            assertThat(report.isApproved()).as("%s: %s", id, report.violations()).isTrue();
        }
    }

    @Test
    void the_funds_have_their_own_benchmark_and_mandate() {
        PortfolioOverview isr = wiring.queries.overview(ISR);
        PortfolioOverview core = wiring.queries.overview(CORE);
        PortfolioOverview world = wiring.queries.overview(WORLD);

        assertThat(isr.benchmark().id()).isEqualTo(core.benchmark().id());
        assertThat(world.benchmark().id()).isNotEqualTo(isr.benchmark().id());
        assertThat(world.benchmark().name()).isEqualTo("MSCI World (demo subset)");
        assertThat(List.of(isr.mandate(), core.mandate(), world.mandate())).doesNotHaveDuplicates();
    }

    @Test
    void the_core_fund_follows_ucits_rules_but_not_the_isr_exclusions() {
        ComplianceReport isrReport = wiring.preTrade.check(ISR, List.of(buy("BATS.L", "1")));
        ComplianceReport coreReport = wiring.preTrade.check(CORE, List.of(buy("BATS.L", "1")));

        assertThat(isrReport.results()).filteredOn(result -> result.code().equals("NORMATIVE_EXCLUSIONS"))
                .singleElement().satisfies(result -> assertThat(result.passed()).isFalse());
        assertThat(coreReport.results()).extracting(RuleResult::code)
                .doesNotContain("NORMATIVE_EXCLUSIONS")
                .contains("SANCTIONS_RUSSIA", "ISSUER_CONCENTRATION", "LARGE_EXPOSURES", "SECTOR_DEVIATION");
    }

    @Test
    void the_world_fund_holds_us_names_and_is_measured_against_the_world_benchmark() {
        var us = wiring.queries.exposure(WORLD, "COUNTRY", "US");
        PortfolioOverview overview = wiring.queries.overview(WORLD);

        assertThat(us.total().percent()).isGreaterThan(new BigDecimal("30"));
        assertThat(overview.riskMetrics().trackingErrorPercent()).isGreaterThan(BigDecimal.ZERO);
        assertThat(overview.riskMetrics().activeSharePercent()).isGreaterThan(BigDecimal.ZERO);
        assertThat(overview.benchmarkSectorBreakdown()).containsKey("INFORMATION_TECHNOLOGY");
    }

    @Test
    void the_world_mandate_caps_carbon_at_seventy_percent_of_the_benchmark() {
        var cockpit = wiring.mandates.cockpit(WORLD, MandateOverrides.none());
        BigDecimal benchmarkCarbon = wiring.compliance.benchmarkCarbonIntensity(wiring.queries.overview(WORLD).benchmark());

        var carbon = cockpit.gauges().stream().filter(g -> g.code().equals("CARBON_INTENSITY")).findFirst().orElseThrow();
        assertThat(carbon.limit()).isEqualByComparingTo(benchmarkCarbon.multiply(new BigDecimal("0.7")).setScale(1, java.math.RoundingMode.HALF_EVEN));
    }

    @Test
    void the_isr_figures_used_by_the_demo_script_did_not_move() {
        assertThat(wiring.queries.exposure(ISR, "SECTOR", "ENERGY").total().percent()).isEqualByComparingTo("11.85");
        assertThat(wiring.queries.overview(ISR).portfolio().totalValue().amount()).isEqualByComparingTo("100000000");
    }
}
