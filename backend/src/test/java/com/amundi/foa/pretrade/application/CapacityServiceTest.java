package com.amundi.foa.pretrade.application;

import static com.amundi.foa.pretrade.application.ApplicationFixture.PORTFOLIO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.amundi.foa.pretrade.application.port.in.OrderRequest;
import com.amundi.foa.pretrade.domain.capacity.CapacityResult;
import com.amundi.foa.pretrade.domain.capacity.CapacityStatus;
import com.amundi.foa.pretrade.domain.compliance.ComplianceReport;
import com.amundi.foa.pretrade.domain.compliance.MandateOverrides;
import com.amundi.foa.pretrade.domain.model.DomainException;
import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.order.ComplianceNotApprovedException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CapacityServiceTest {

    private final ApplicationFixture fixture = new ApplicationFixture();
    private final List<OrderRequest> buyAlpha = List.of(new OrderRequest("BUY", "Alpha", new BigDecimal("10000000"), null));

    @Test
    void the_maximum_size_is_searched_on_the_real_mandate() {
        CapacityResult result = fixture.capacity.findMax(PORTFOLIO, buyAlpha, MandateOverrides.none());

        assertThat(result.status()).isEqualTo(CapacityStatus.REDUCED);
        assertThat(result.maximalOrders()).singleElement().satisfies(order -> assertThat(order.amount()).isEqualTo(Money.millions("5")));
    }

    @Test
    void sandbox_overrides_change_the_capacity() {
        MandateOverrides looser = MandateOverrides.of(Map.of("issuerLimit", new BigDecimal("50")));

        CapacityResult result = fixture.capacity.findMax(PORTFOLIO, buyAlpha, looser);

        assertThat(result.status()).isEqualTo(CapacityStatus.WITHIN_MANDATE);
        assertThat(result.maximalOrders()).singleElement().satisfies(order -> assertThat(order.amount()).isEqualTo(Money.millions("10")));
    }

    @Test
    void invalid_overrides_are_rejected() {
        MandateOverrides invalid = MandateOverrides.of(Map.of("issuerLimit", new BigDecimal("0")));

        assertThatThrownBy(() -> fixture.capacity.findMax(PORTFOLIO, buyAlpha, invalid)).isInstanceOf(DomainException.class);
    }

    @Test
    void a_compliance_check_with_overrides_is_judged_on_the_changed_limits() {
        MandateOverrides stricter = MandateOverrides.of(Map.of("issuerLimit", new BigDecimal("35")));
        List<OrderRequest> unchanged = List.of(new OrderRequest("BUY", "Alpha", new BigDecimal("1000000"), null));

        ComplianceReport sandbox = fixture.preTrade.check(PORTFOLIO, unchanged, stricter);

        assertThat(fixture.preTrade.check(PORTFOLIO, unchanged).isApproved()).isTrue();
        assertThat(sandbox.isApproved()).isFalse();
        assertThat(sandbox.violations()).extracting(result -> result.code()).containsExactly("ISSUER_CONCENTRATION");
    }

    @Test
    void a_draft_is_always_checked_against_the_real_mandate() {
        List<OrderRequest> aboveRealLimit = List.of(new OrderRequest("BUY", "Alpha", new BigDecimal("6000000"), null));

        assertThatThrownBy(() -> fixture.preTrade.prepare(PORTFOLIO, aboveRealLimit))
                .isInstanceOf(ComplianceNotApprovedException.class);
    }
}
