package com.amundi.foa.pretrade.domain;

import static com.amundi.foa.pretrade.domain.MarketFixture.benchmark;
import static com.amundi.foa.pretrade.domain.MarketFixture.referencePortfolio;
import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.domain.compliance.ComplianceEngine;
import com.amundi.foa.pretrade.domain.compliance.RuleResult;
import com.amundi.foa.pretrade.domain.compliance.SectorDeviationRule;
import com.amundi.foa.pretrade.domain.lookthrough.LookThroughEngine;
import com.amundi.foa.pretrade.domain.model.Sector;
import com.amundi.foa.pretrade.domain.model.Weight;
import com.amundi.foa.pretrade.domain.port.InstrumentCatalog;
import org.junit.jupiter.api.Test;

/**
 * Reference portfolio sectors (look-through): IT 40, Energy 6, Financials 34, Utilities 10.
 * Benchmark: IT 40, Energy 20, Financials 30, Utilities 10. The largest gap is Energy at -14 points.
 */
class SectorDeviationRuleTest {

    private final InstrumentCatalog catalog = MarketFixture.catalog();
    private final ComplianceEngine engine = new ComplianceEngine(new LookThroughEngine(catalog), catalog);

    private RuleResult evaluate(String bandPercent) {
        return new SectorDeviationRule(Weight.ofPercent(bandPercent)).evaluate(engine.contextOf(referencePortfolio(), benchmark()));
    }

    @Test
    void the_context_carries_portfolio_and_benchmark_sector_weights() {
        var context = engine.contextOf(referencePortfolio(), benchmark());

        assertThat(context.sectorWeights().get(Sector.ENERGY).percent()).isEqualByComparingTo("6.00");
        assertThat(context.benchmarkSectorWeights().get(Sector.ENERGY).percent()).isEqualByComparingTo("20.00");
        assertThat(context.sectorWeights()).doesNotContainKey(Sector.DIVERSIFIED);
    }

    @Test
    void a_sector_beyond_the_band_rejects_the_portfolio_and_is_named() {
        RuleResult result = evaluate("5");

        assertThat(result.code()).isEqualTo("SECTOR_DEVIATION");
        assertThat(result.passed()).isFalse();
        assertThat(result.justification()).contains("Energy").contains("-14.00");
    }

    @Test
    void a_wide_enough_band_approves() {
        RuleResult result = evaluate("15");

        assertThat(result.passed()).isTrue();
    }

    @Test
    void the_band_is_an_editable_parameter() {
        var rule = new SectorDeviationRule(Weight.ofPercent("5"));

        assertThat(rule.parameters()).singleElement().satisfies(parameter -> {
            assertThat(parameter.key()).isEqualTo("sectorBand");
            assertThat(parameter.value()).isEqualByComparingTo("5");
        });
        assertThat(rule.withParameters(java.util.Map.of("sectorBand", new java.math.BigDecimal("15")))
                .evaluate(engine.contextOf(referencePortfolio(), benchmark())).passed()).isTrue();
    }

    @Test
    void the_gauge_shows_the_widest_deviation_against_the_band() {
        var gauge = new SectorDeviationRule(Weight.ofPercent("15"))
                .gauge(engine.contextOf(referencePortfolio(), benchmark())).orElseThrow();

        assertThat(gauge.current()).isEqualByComparingTo("14.00");
        assertThat(gauge.limit()).isEqualByComparingTo("15");
        assertThat(gauge.status().name()).isEqualTo("WATCH");
    }
}
