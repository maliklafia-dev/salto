package com.amundi.foa.pretrade.domain;

import static com.amundi.foa.pretrade.domain.MarketFixture.ALPHA;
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

class CapacityEdgeCasesTest {

    private final InstrumentCatalog catalog = MarketFixture.catalog();
    private final CapacityEngine capacity = new CapacityEngine(new ComplianceEngine(new LookThroughEngine(catalog), catalog));
    private final Mandate mandate = new Mandate("Edge mandate", List.of(new IssuerConcentrationRule(Weight.ofPercent("45"))));

    @Test
    void an_approved_order_below_one_thousand_euros_stays_within_the_mandate_as_requested() {
        ProposedOrder tiny = ProposedOrder.buy(ALPHA, Money.eur("500"));

        CapacityResult result = capacity.search(referencePortfolio(), benchmark(), mandate, List.of(tiny));

        assertThat(result.status()).isEqualTo(CapacityStatus.WITHIN_MANDATE);
        assertThat(result.maximalOrders()).containsExactly(tiny);
        assertThat(result.scalePercent()).isEqualByComparingTo("100.00");
    }
}
