package com.amundi.foa.pretrade.domain;

import static com.amundi.foa.pretrade.domain.MarketFixture.ALPHA;
import static com.amundi.foa.pretrade.domain.MarketFixture.BRAVO;
import static com.amundi.foa.pretrade.domain.MarketFixture.CHARLIE;
import static com.amundi.foa.pretrade.domain.MarketFixture.DELTA;
import static com.amundi.foa.pretrade.domain.MarketFixture.FUND_MIX;
import static com.amundi.foa.pretrade.domain.MarketFixture.FUND_OF_FUNDS;
import static com.amundi.foa.pretrade.domain.MarketFixture.LOOP;
import static com.amundi.foa.pretrade.domain.MarketFixture.portfolio;
import static com.amundi.foa.pretrade.domain.MarketFixture.referencePortfolio;
import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.domain.lookthrough.ExposureReport;
import com.amundi.foa.pretrade.domain.lookthrough.ExposureType;
import com.amundi.foa.pretrade.domain.lookthrough.LookThroughEngine;
import com.amundi.foa.pretrade.domain.lookthrough.LookThroughLine;
import com.amundi.foa.pretrade.domain.model.InstrumentId;
import com.amundi.foa.pretrade.domain.model.Weight;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class LookThroughEngineTest {

    private final LookThroughEngine engine = new LookThroughEngine(MarketFixture.catalog());

    @Test
    void funds_are_replaced_by_their_constituents_weighted_by_the_fund_position() {
        Map<InstrumentId, Weight> weights = engine.underlyingWeights(referencePortfolio());

        assertThat(weights).doesNotContainKey(FUND_MIX);
        assertThat(weights.get(ALPHA).percent()).isEqualByComparingTo("40.00");
        assertThat(weights.get(BRAVO).percent()).isEqualByComparingTo("6.00");
        assertThat(weights.get(CHARLIE).percent()).isEqualByComparingTo("34.00");
        assertThat(weights.get(DELTA).percent()).isEqualByComparingTo("10.00");
    }

    @Test
    void sector_exposure_adds_direct_and_look_through_weights_and_names_the_fund() {
        ExposureReport report = engine.exposure(referencePortfolio(), ExposureType.SECTOR, "information_technology");

        assertThat(report.total().percent()).isEqualByComparingTo("40.00");
        assertThat(report.direct().percent()).isEqualByComparingTo("30.00");
        assertThat(report.lookThrough().percent()).isEqualByComparingTo("10.00");
        assertThat(report.contributions()).hasSize(2);
        LookThroughLine viaFund = report.contributions().stream().filter(line -> !line.isDirect()).findFirst().orElseThrow();
        assertThat(viaFund.instrument().id()).isEqualTo(ALPHA);
        assertThat(viaFund.viaFund().id()).isEqualTo(FUND_MIX);
        assertThat(viaFund.weight().percent()).isEqualByComparingTo("10.00");
    }

    @Test
    void contributions_are_sorted_by_decreasing_weight() {
        ExposureReport report = engine.exposure(referencePortfolio(), ExposureType.COUNTRY, "FR");

        assertThat(report.total().percent()).isEqualByComparingTo("46.00");
        assertThat(report.contributions()).extracting(line -> line.weight().percent().toPlainString())
                .containsExactly("30.00", "10.00", "6.00");
    }

    @Test
    void breakdown_groups_look_through_weights_by_key_in_decreasing_order() {
        Map<String, Weight> breakdown = engine.breakdown(referencePortfolio(), ExposureType.COUNTRY);

        assertThat(breakdown.keySet()).containsExactly("FR", "DE", "GB");
        assertThat(breakdown.get("FR").percent()).isEqualByComparingTo("46.00");
        assertThat(breakdown.get("DE").percent()).isEqualByComparingTo("34.00");
    }

    @Test
    void nested_funds_are_decomposed_and_attributed_to_the_fund_held() {
        List<LookThroughLine> lines = engine.decompose(portfolio("90", FUND_OF_FUNDS, "10"));

        assertThat(lines).allSatisfy(line -> assertThat(line.viaFund().id()).isEqualTo(FUND_OF_FUNDS));
        Map<InstrumentId, Weight> weights = engine.underlyingWeights(portfolio("90", FUND_OF_FUNDS, "10"));
        assertThat(weights.get(CHARLIE).percent()).isEqualByComparingTo("6.00");
        assertThat(weights.get(ALPHA).percent()).isEqualByComparingTo("2.50");
    }

    @Test
    void self_referencing_fund_stops_at_the_maximum_depth() {
        List<LookThroughLine> lines = engine.decompose(portfolio("90", LOOP, "10"));

        assertThat(lines).singleElement().satisfies(line -> {
            assertThat(line.instrument().id()).isEqualTo(LOOP);
            assertThat(line.weight().percent()).isEqualByComparingTo("10.00");
        });
    }
}
