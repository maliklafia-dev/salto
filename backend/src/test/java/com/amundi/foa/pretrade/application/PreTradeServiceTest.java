package com.amundi.foa.pretrade.application;

import static com.amundi.foa.pretrade.application.ApplicationFixture.PORTFOLIO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.amundi.foa.pretrade.application.port.in.OrderRequest;
import com.amundi.foa.pretrade.domain.MarketFixture;
import com.amundi.foa.pretrade.domain.compliance.ComplianceReport;
import com.amundi.foa.pretrade.domain.compliance.ComplianceStatus;
import com.amundi.foa.pretrade.domain.model.InsufficientHoldingException;
import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.order.ComplianceNotApprovedException;
import com.amundi.foa.pretrade.domain.order.OrderDraft;
import com.amundi.foa.pretrade.domain.simulation.SimulationResult;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class PreTradeServiceTest {

    private final ApplicationFixture fixture = new ApplicationFixture();

    private final List<OrderRequest> rotation = List.of(
            new OrderRequest("SELL", "Charlie", new BigDecimal("5000000"), null),
            new OrderRequest("BUY", "Bravo", new BigDecimal("5000000"), null));

    private final List<OrderRequest> coal = List.of(
            new OrderRequest("BUY", "Materials Fund", new BigDecimal("10000000"), null));

    @Test
    void simulation_resolves_orders_and_returns_the_shadow_portfolio() {
        SimulationResult result = fixture.preTrade.simulate(PORTFOLIO, rotation);

        assertThat(result.shadow().marketValueOf(MarketFixture.BRAVO)).isEqualTo(Money.millions("5"));
        assertThat(result.benchmark().name()).isEqualTo("Test benchmark");
    }

    @Test
    void compliance_check_judges_the_shadow_portfolio_against_the_mandate() {
        ComplianceReport approved = fixture.preTrade.check(PORTFOLIO, rotation);
        ComplianceReport rejected = fixture.preTrade.check(PORTFOLIO, coal);

        assertThat(approved.status()).isEqualTo(ComplianceStatus.APPROVED);
        assertThat(rejected.status()).isEqualTo(ComplianceStatus.REJECTED);
    }

    @Test
    void draft_is_prepared_only_for_an_approved_reallocation() {
        OrderDraft draft = fixture.preTrade.prepare(PORTFOLIO, rotation);

        assertThat(draft.lines()).hasSize(2);
        assertThatThrownBy(() -> fixture.preTrade.prepare(PORTFOLIO, coal))
                .isInstanceOf(ComplianceNotApprovedException.class);
    }

    @Test
    void impossible_orders_surface_the_business_error() {
        List<OrderRequest> oversell = List.of(new OrderRequest("SELL", "Charlie", new BigDecimal("50000000"), null));

        assertThatThrownBy(() -> fixture.preTrade.simulate(PORTFOLIO, oversell))
                .isInstanceOf(InsufficientHoldingException.class);
    }
}
