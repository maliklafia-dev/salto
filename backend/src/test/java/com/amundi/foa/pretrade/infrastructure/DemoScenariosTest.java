package com.amundi.foa.pretrade.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.amundi.foa.pretrade.application.port.in.OrderRequest;
import com.amundi.foa.pretrade.domain.compliance.ComplianceReport;
import com.amundi.foa.pretrade.domain.compliance.ComplianceStatus;
import com.amundi.foa.pretrade.domain.compliance.RuleResult;
import com.amundi.foa.pretrade.domain.lookthrough.ExposureReport;
import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.order.ComplianceNotApprovedException;
import com.amundi.foa.pretrade.domain.order.OrderDraft;
import com.amundi.foa.pretrade.domain.simulation.SimulationResult;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The scenarios of the portfolio manager demo, pinned on the demo dataset.
 */
class DemoScenariosTest {

    private static final String ISR = "AMUNDI-EUR-ISR";

    private final DemoWiring wiring = new DemoWiring();

    private static OrderRequest order(String side, String instrument, String millions) {
        return new OrderRequest(side, instrument, new BigDecimal(millions).movePointRight(6), null);
    }

    private static RuleResult rule(ComplianceReport report, String code) {
        return report.results().stream().filter(r -> r.code().equals(code)).findFirst().orElseThrow();
    }

    @Test
    void current_portfolio_is_compliant_with_its_mandate() {
        ComplianceReport report = wiring.compliance.check(wiring.dataset.portfolio(), wiring.dataset.benchmark(),
                wiring.dataset.mandate());

        assertThat(report.status()).isEqualTo(ComplianceStatus.APPROVED);
        assertThat(wiring.dataset.portfolio().totalValue()).isEqualTo(Money.millions("100"));
    }

    @Test
    void real_energy_exposure_includes_the_etfs() {
        ExposureReport energy = wiring.queries.exposure(ISR, "SECTOR", "energie");

        assertThat(energy.total().percent()).isEqualByComparingTo("11.85");
        assertThat(energy.direct().percent()).isEqualByComparingTo("7.00");
        assertThat(energy.lookThrough().percent()).isEqualByComparingTo("4.85");
        assertThat(energy.contributions()).filteredOn(line -> !line.isDirect())
                .anySatisfy(line -> assertThat(line.viaFund().name()).isEqualTo("Amundi MSCI Europe Energy UCITS ETF"));
    }

    @Test
    void no_hidden_russian_exposure() {
        assertThat(wiring.queries.exposure(ISR, "COUNTRY", "Russie").total().isZero()).isTrue();
    }

    @Test
    void selling_five_millions_of_totalenergies_for_asml_breaches_the_ten_percent_issuer_limit() {
        List<OrderRequest> swap = List.of(order("SELL", "TotalEnergies", "5"), order("BUY", "ASML", "5"));

        SimulationResult simulation = wiring.preTrade.simulate(ISR, swap);
        ComplianceReport report = wiring.preTrade.check(ISR, swap);

        assertThat(simulation.after().trackingErrorPercent()).isNotEqualByComparingTo(simulation.before().trackingErrorPercent());
        assertThat(report.status()).isEqualTo(ComplianceStatus.REJECTED);
        assertThat(rule(report, "ISSUER_CONCENTRATION").passed()).isFalse();
        assertThat(rule(report, "ISSUER_CONCENTRATION").justification()).contains("ASML").contains("12.62%");
        assertThatThrownBy(() -> wiring.preTrade.prepare(ISR, swap)).isInstanceOf(ComplianceNotApprovedException.class);
    }

    @Test
    void the_same_swap_for_two_millions_is_approved_and_drafted() {
        List<OrderRequest> swap = List.of(order("SELL", "TotalEnergies", "2"), order("BUY", "ASML", "2"));

        ComplianceReport report = wiring.preTrade.check(ISR, swap);
        OrderDraft draft = wiring.preTrade.prepare(ISR, swap);

        assertThat(report.status()).isEqualTo(ComplianceStatus.APPROVED);
        assertThat(rule(report, "ISSUER_CONCENTRATION").justification()).contains("9.62%");
        assertThat(draft.lines()).extracting(line -> line.quantity()).containsExactly(36_363L, 3_076L);
    }

    @Test
    void adding_two_millions_of_lvmh_breaches_the_issuer_limit_through_the_etf() {
        ComplianceReport report = wiring.preTrade.check(ISR, List.of(order("BUY", "LVMH", "2")));

        assertThat(report.status()).isEqualTo(ComplianceStatus.REJECTED);
        assertThat(rule(report, "ISSUER_CONCENTRATION").justification()).contains("LVMH").contains("10.81%");
    }

    @Test
    void the_materials_etf_hides_thermal_coal_and_raises_carbon_intensity() {
        ComplianceReport report = wiring.preTrade.check(ISR, List.of(order("BUY", "Materials", "3")));

        assertThat(report.status()).isEqualTo(ComplianceStatus.REJECTED);
        assertThat(rule(report, "NORMATIVE_EXCLUSIONS").passed()).isFalse();
        assertThat(rule(report, "NORMATIVE_EXCLUSIONS").justification()).contains("Glencore");
        assertThat(rule(report, "CARBON_INTENSITY").passed()).isFalse();
    }

    @Test
    void russian_issuers_weapons_and_tobacco_are_excluded() {
        assertThat(rule(wiring.preTrade.check(ISR, List.of(order("BUY", "Lukoil", "1"))), "SANCTIONS_RUSSIA").passed()).isFalse();
        assertThat(rule(wiring.preTrade.check(ISR, List.of(order("BUY", "BAE Systems", "1"))), "NORMATIVE_EXCLUSIONS").passed()).isFalse();
        assertThat(rule(wiring.preTrade.check(ISR, List.of(order("BUY", "British American Tobacco", "1"))), "NORMATIVE_EXCLUSIONS").passed()).isFalse();
    }

    @Test
    void the_rejected_five_million_swap_can_go_up_to_2_38_million() {
        List<OrderRequest> swap = List.of(order("SELL", "TotalEnergies", "5"), order("BUY", "ASML", "5"));

        var result = wiring.capacity.findMax(ISR, swap, com.amundi.foa.pretrade.domain.compliance.MandateOverrides.none());

        assertThat(result.status()).isEqualTo(com.amundi.foa.pretrade.domain.capacity.CapacityStatus.REDUCED);
        assertThat(result.scalePercent()).isEqualByComparingTo("47.60");
        assertThat(result.maximalOrders()).extracting(o -> o.amount()).containsOnly(Money.eur("2380000"));
        assertThat(result.evaluations()).isLessThanOrEqualTo(60);
    }

    @Test
    void buying_the_materials_etf_has_no_compliant_size_because_it_holds_excluded_names() {
        var result = wiring.capacity.findMax(ISR, List.of(order("BUY", "MATR.PA", "3")),
                com.amundi.foa.pretrade.domain.compliance.MandateOverrides.none());

        assertThat(result.status()).isEqualTo(com.amundi.foa.pretrade.domain.capacity.CapacityStatus.NONE);
    }

    @Test
    void the_demo_mandate_exposes_issuer_carbon_and_sector_gauges_none_of_them_in_breach() {
        var cockpit = wiring.mandates.cockpit(ISR, com.amundi.foa.pretrade.domain.compliance.MandateOverrides.none());

        assertThat(cockpit.gauges()).extracting(g -> g.code())
                .containsExactly("ISSUER_CONCENTRATION", "CARBON_INTENSITY", "SECTOR_DEVIATION");
        assertThat(cockpit.gauges()).noneMatch(g -> g.status() == com.amundi.foa.pretrade.domain.compliance.GaugeStatus.BREACH);
    }
}
