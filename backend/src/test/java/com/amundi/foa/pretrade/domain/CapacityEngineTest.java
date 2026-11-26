package com.amundi.foa.pretrade.domain;

import static com.amundi.foa.pretrade.domain.MarketFixture.ALPHA;
import static com.amundi.foa.pretrade.domain.MarketFixture.CHARLIE;
import static com.amundi.foa.pretrade.domain.MarketFixture.FUND_MAT;
import static com.amundi.foa.pretrade.domain.MarketFixture.benchmark;
import static com.amundi.foa.pretrade.domain.MarketFixture.referencePortfolio;
import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.domain.capacity.CapacityEngine;
import com.amundi.foa.pretrade.domain.capacity.CapacityResult;
import com.amundi.foa.pretrade.domain.capacity.CapacityStatus;
import com.amundi.foa.pretrade.domain.compliance.ComplianceEngine;
import com.amundi.foa.pretrade.domain.compliance.IssuerConcentrationRule;
import com.amundi.foa.pretrade.domain.compliance.Mandate;
import com.amundi.foa.pretrade.domain.lookthrough.LookThroughEngine;
import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.model.ProposedOrder;
import com.amundi.foa.pretrade.domain.model.Weight;
import com.amundi.foa.pretrade.domain.port.InstrumentCatalog;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Reference portfolio: Alpha is 40% of total assets once the fund is looked through, so an issuer limit of 45%
 * leaves room for 5 M EUR more.
 */
class CapacityEngineTest {

    private final InstrumentCatalog catalog = MarketFixture.catalog();
    private final CapacityEngine capacity = new CapacityEngine(new ComplianceEngine(new LookThroughEngine(catalog), catalog));

    private Mandate issuerLimit(String percent) {
        return new Mandate("Capacity mandate", List.of(new IssuerConcentrationRule(Weight.ofPercent(percent))));
    }

    private CapacityResult search(Mandate mandate, ProposedOrder... orders) {
        return capacity.search(referencePortfolio(), benchmark(), mandate, List.of(orders));
    }

    @Test
    void a_rejected_buy_is_scaled_down_to_the_largest_compliant_amount() {
        CapacityResult result = search(issuerLimit("45"), ProposedOrder.buy(ALPHA, Money.millions("10")));

        assertThat(result.status()).isEqualTo(CapacityStatus.REDUCED);
        assertThat(result.requestedReport().orElseThrow().isApproved()).isFalse();
        assertThat(result.maximalOrders()).singleElement().satisfies(order -> assertThat(order.amount()).isEqualTo(Money.millions("5")));
        assertThat(result.scalePercent()).isEqualByComparingTo("50.00");
        assertThat(result.maximalReport().orElseThrow().isApproved()).isTrue();
    }

    @Test
    void an_approved_buy_reports_how_far_it_could_go() {
        CapacityResult result = search(issuerLimit("45"), ProposedOrder.buy(ALPHA, Money.millions("2")));

        assertThat(result.status()).isEqualTo(CapacityStatus.WITHIN_MANDATE);
        assertThat(result.requestedReport().orElseThrow().isApproved()).isTrue();
        assertThat(result.maximalOrders()).singleElement().satisfies(order -> assertThat(order.amount()).isEqualTo(Money.millions("5")));
        assertThat(result.scalePercent()).isEqualByComparingTo("250.00");
    }

    @Test
    void a_portfolio_already_in_breach_that_the_orders_do_not_fix_has_no_compliant_size() {
        CapacityResult result = search(issuerLimit("30"), ProposedOrder.buy(ALPHA, Money.millions("2")));

        assertThat(result.status()).isEqualTo(CapacityStatus.NONE);
        assertThat(result.maximalOrders()).isEmpty();
        assertThat(result.maximalReport()).isEmpty();
    }

    @Test
    void a_buy_of_an_excluded_instrument_has_no_compliant_size() {
        Mandate mandate = new Mandate("Exclusion mandate", List.of(new com.amundi.foa.pretrade.domain.compliance.ExclusionRule(
                "EXCLUSIONS", "No coal", com.amundi.foa.pretrade.domain.compliance.InstrumentSpecifications
                        .involvedIn(com.amundi.foa.pretrade.domain.model.ControversialActivity.THERMAL_COAL))));

        CapacityResult result = search(mandate, ProposedOrder.buy(FUND_MAT, Money.millions("3")));

        assertThat(result.status()).isEqualTo(CapacityStatus.NONE);
    }

    @Test
    void both_legs_of_a_swap_keep_their_proportions() {
        CapacityResult result = search(issuerLimit("45"),
                ProposedOrder.sell(CHARLIE, Money.millions("8")), ProposedOrder.buy(ALPHA, Money.millions("8")));

        assertThat(result.status()).isEqualTo(CapacityStatus.REDUCED);
        assertThat(result.maximalOrders()).extracting(ProposedOrder::amount)
                .containsExactly(Money.millions("5"), Money.millions("5"));
    }

    @Test
    void orders_the_portfolio_cannot_even_settle_report_no_requested_verdict_and_scale_to_what_it_can() {
        CapacityResult result = search(issuerLimit("90"), ProposedOrder.buy(ALPHA, Money.millions("20")));

        assertThat(result.requestedReport()).isEmpty();
        assertThat(result.status()).isEqualTo(CapacityStatus.REDUCED);
        assertThat(result.maximalOrders()).singleElement().satisfies(order -> assertThat(order.amount()).isEqualTo(Money.millions("10")));
        assertThat(result.scalePercent()).isEqualByComparingTo("50.00");
    }

    @Test
    void the_search_stays_within_the_evaluation_budget() {
        CapacityResult result = search(issuerLimit("45"), ProposedOrder.buy(ALPHA, Money.millions("10")));

        assertThat(result.evaluations()).isBetween(1, 60);
    }

    @Test
    void amounts_are_rounded_down_to_a_thousand_euros() {
        CapacityResult result = search(issuerLimit("45.0005"), ProposedOrder.buy(ALPHA, Money.millions("10")));

        assertThat(result.maximalOrders().get(0).amount().amount().remainder(java.math.BigDecimal.valueOf(1000)))
                .isEqualByComparingTo("0");
    }
}
