package com.amundi.foa.pretrade.domain;

import static com.amundi.foa.pretrade.domain.MarketFixture.BRAVO;
import static com.amundi.foa.pretrade.domain.MarketFixture.CHARLIE;
import static com.amundi.foa.pretrade.domain.MarketFixture.referencePortfolio;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.amundi.foa.pretrade.domain.model.InsufficientCashException;
import com.amundi.foa.pretrade.domain.model.InsufficientHoldingException;
import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.model.Portfolio;
import com.amundi.foa.pretrade.domain.model.ProposedOrder;
import java.util.List;
import org.junit.jupiter.api.Test;

class PortfolioTest {

    private final Portfolio portfolio = referencePortfolio();

    @Test
    void applying_orders_returns_a_shadow_portfolio_and_leaves_the_current_one_untouched() {
        Portfolio shadow = portfolio.apply(List.of(
                ProposedOrder.sell(CHARLIE, Money.millions("10")),
                ProposedOrder.buy(BRAVO, Money.millions("10"))));

        assertThat(shadow).isNotSameAs(portfolio);
        assertThat(shadow.marketValueOf(CHARLIE)).isEqualTo(Money.millions("20"));
        assertThat(shadow.marketValueOf(BRAVO)).isEqualTo(Money.millions("10"));
        assertThat(shadow.totalValue()).isEqualTo(portfolio.totalValue());
        assertThat(portfolio.marketValueOf(CHARLIE)).isEqualTo(Money.millions("30"));
        assertThat(portfolio.marketValueOf(BRAVO)).isEqualTo(Money.ZERO);
    }

    @Test
    void sells_are_applied_before_buys_so_proceeds_fund_purchases() {
        Portfolio shadow = portfolio.apply(List.of(
                ProposedOrder.buy(BRAVO, Money.millions("15")),
                ProposedOrder.sell(CHARLIE, Money.millions("10"))));

        assertThat(shadow.cash()).isEqualTo(Money.millions("5"));
        assertThat(shadow.marketValueOf(BRAVO)).isEqualTo(Money.millions("15"));
    }

    @Test
    void selling_a_whole_position_removes_it() {
        Portfolio shadow = portfolio.apply(List.of(ProposedOrder.sell(CHARLIE, Money.millions("30"))));

        assertThat(shadow.positionOf(CHARLIE)).isEmpty();
        assertThat(shadow.cash()).isEqualTo(Money.millions("40"));
    }

    @Test
    void selling_more_than_held_is_refused() {
        assertThatThrownBy(() -> portfolio.apply(List.of(ProposedOrder.sell(CHARLIE, Money.millions("31")))))
                .isInstanceOf(InsufficientHoldingException.class)
                .hasMessageContaining("CHARLIE");
    }

    @Test
    void buying_more_than_available_cash_is_refused() {
        assertThatThrownBy(() -> portfolio.apply(List.of(ProposedOrder.buy(BRAVO, Money.millions("11")))))
                .isInstanceOf(InsufficientCashException.class);
    }
}
