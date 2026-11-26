package com.amundi.foa.pretrade.domain;

import static com.amundi.foa.pretrade.domain.MarketFixture.benchmark;
import static com.amundi.foa.pretrade.domain.MarketFixture.referencePortfolio;
import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.domain.compliance.CarbonIntensityRule;
import com.amundi.foa.pretrade.domain.compliance.ComplianceEngine;
import com.amundi.foa.pretrade.domain.compliance.GaugeStatus;
import com.amundi.foa.pretrade.domain.compliance.IssuerConcentrationRule;
import com.amundi.foa.pretrade.domain.compliance.Mandate;
import com.amundi.foa.pretrade.domain.compliance.MandateCockpit;
import com.amundi.foa.pretrade.domain.compliance.RuleGauge;
import com.amundi.foa.pretrade.domain.compliance.SectorDeviationRule;
import com.amundi.foa.pretrade.domain.lookthrough.LookThroughEngine;
import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.model.Sector;
import com.amundi.foa.pretrade.domain.model.Weight;
import com.amundi.foa.pretrade.domain.port.InstrumentCatalog;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class MandateCockpitTest {

    private final InstrumentCatalog catalog = MarketFixture.catalog();
    private final ComplianceEngine engine = new ComplianceEngine(new LookThroughEngine(catalog), catalog);

    private MandateCockpit cockpit(String issuerLimitPercent, String sectorBandPercent) {
        Mandate mandate = new Mandate("Cockpit mandate", List.of(
                new IssuerConcentrationRule(Weight.ofPercent(issuerLimitPercent)),
                new CarbonIntensityRule(),
                new SectorDeviationRule(Weight.ofPercent(sectorBandPercent))));
        return engine.cockpit(referencePortfolio(), benchmark(), mandate);
    }

    @Test
    void the_cockpit_has_one_gauge_per_measurable_rule_with_value_limit_and_status() {
        MandateCockpit cockpit = cockpit("42", "15");

        assertThat(cockpit.mandate()).isEqualTo("Cockpit mandate");
        assertThat(cockpit.totalAssets()).isEqualTo(Money.millions("100"));
        assertThat(cockpit.gauges()).extracting(RuleGauge::code)
                .containsExactly("ISSUER_CONCENTRATION", "CARBON_INTENSITY", "SECTOR_DEVIATION");
        RuleGauge issuer = cockpit.gauges().get(0);
        assertThat(issuer.current()).isEqualByComparingTo("40.00");
        assertThat(issuer.limit()).isEqualByComparingTo("42");
        assertThat(issuer.status()).isEqualTo(GaugeStatus.WATCH);
    }

    @Test
    void the_carbon_gauge_compares_the_portfolio_with_the_benchmark() {
        RuleGauge carbon = cockpit("45", "15").gauges().get(1);

        assertThat(carbon.current()).isEqualByComparingTo("53.0");
        assertThat(carbon.limit()).isEqualByComparingTo("75.5");
        assertThat(carbon.status()).isEqualTo(GaugeStatus.OK);
    }

    @Test
    void a_gauge_above_its_limit_is_a_breach_and_one_far_below_is_ok() {
        MandateCockpit cockpit = cockpit("30", "15");

        assertThat(cockpit.gauges().get(0).status()).isEqualTo(GaugeStatus.BREACH);
        assertThat(cockpit.gauges().get(1).status()).isEqualTo(GaugeStatus.OK);
    }

    @Test
    void gauge_status_is_watch_from_ninety_percent_of_the_limit() {
        BigDecimal limit = new BigDecimal("50");

        assertThat(RuleGauge.of("X", "x", new BigDecimal("44.9"), limit, "%").status()).isEqualTo(GaugeStatus.OK);
        assertThat(RuleGauge.of("X", "x", new BigDecimal("45"), limit, "%").status()).isEqualTo(GaugeStatus.WATCH);
        assertThat(RuleGauge.of("X", "x", new BigDecimal("50"), limit, "%").status()).isEqualTo(GaugeStatus.WATCH);
        assertThat(RuleGauge.of("X", "x", new BigDecimal("50.01"), limit, "%").status()).isEqualTo(GaugeStatus.BREACH);
        assertThat(RuleGauge.of("X", "x", new BigDecimal("0.5"), BigDecimal.ZERO, "%").status()).isEqualTo(GaugeStatus.BREACH);
    }

    @Test
    void issuers_are_listed_by_ascending_headroom_in_percent_and_euros() {
        MandateCockpit cockpit = cockpit("42", "15");

        var closest = cockpit.issuers().get(0);
        assertThat(closest.issuer()).isEqualTo("Alpha");
        assertThat(closest.weight().percent()).isEqualByComparingTo("40.00");
        assertThat(closest.headroom().percent()).isEqualByComparingTo("2.00");
        assertThat(closest.headroomAmount()).isEqualTo(Money.millions("2"));
        assertThat(cockpit.issuers()).hasSizeLessThanOrEqualTo(8);
        assertThat(cockpit.issuers()).isSortedAccordingTo(
                java.util.Comparator.comparing(issuer -> issuer.headroom()));
    }

    @Test
    void sector_deviations_are_sorted_by_widest_gap_and_the_band_is_reported() {
        MandateCockpit cockpit = cockpit("45", "15");

        assertThat(cockpit.sectorBand().percent()).isEqualByComparingTo("15.00");
        var widest = cockpit.sectors().get(0);
        assertThat(widest.sector()).isEqualTo(Sector.ENERGY);
        assertThat(widest.active().percent()).isEqualByComparingTo("-14.00");
    }

    @Test
    void a_mandate_without_sector_rule_has_no_band() {
        Mandate mandate = new Mandate("Plain", List.of(new IssuerConcentrationRule(Weight.ofPercent("45"))));

        assertThat(engine.cockpit(referencePortfolio(), benchmark(), mandate).sectorBand()).isNull();
    }
}
