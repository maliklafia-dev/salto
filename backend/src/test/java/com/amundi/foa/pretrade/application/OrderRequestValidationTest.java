package com.amundi.foa.pretrade.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.amundi.foa.pretrade.application.port.in.OrderRequest;
import com.amundi.foa.pretrade.application.service.InstrumentResolver;
import com.amundi.foa.pretrade.application.service.OrderRequestTranslator;
import com.amundi.foa.pretrade.domain.MarketFixture;
import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.model.ProposedOrder;
import com.amundi.foa.pretrade.domain.model.Side;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class OrderRequestValidationTest {

    private final OrderRequestTranslator translator = new OrderRequestTranslator(new InstrumentResolver(MarketFixture.catalog()));

    private static OrderRequest order(String side, String instrument, String amount) {
        return new OrderRequest(side, instrument, amount == null ? null : new BigDecimal(amount), null);
    }

    @Test
    void translates_valid_orders_into_domain_orders() {
        List<ProposedOrder> orders = translator.translate(List.of(
                order("sell", "Charlie", "5000000"),
                new OrderRequest("BUY", "BRAVO", new BigDecimal("2000000"), new BigDecimal("49.5"))));

        assertThat(orders).containsExactly(
                new ProposedOrder(Side.SELL, MarketFixture.CHARLIE, Money.millions("5"), null),
                new ProposedOrder(Side.BUY, MarketFixture.BRAVO, Money.millions("2"), Money.eur("49.50")));
    }

    @Test
    void rejects_an_empty_order_list() {
        assertThatThrownBy(() -> translator.translate(List.of())).isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> translator.translate(null)).isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void rejects_more_than_twenty_orders() {
        List<OrderRequest> many = Collections.nCopies(21, order("BUY", "ALPHA", "1000"));

        assertThatThrownBy(() -> translator.translate(many))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("20");
    }

    @Test
    void rejects_an_unknown_side() {
        assertThatThrownBy(() -> translator.translate(List.of(order("HOLD", "ALPHA", "1000"))))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("side");
    }

    @Test
    void rejects_amounts_outside_bounds() {
        assertThatThrownBy(() -> translator.translate(List.of(order("BUY", "ALPHA", null))))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> translator.translate(List.of(order("BUY", "ALPHA", "0.5"))))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> translator.translate(List.of(order("BUY", "ALPHA", "1000000001"))))
                .isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void rejects_blank_or_oversized_instrument_references_and_negative_limits() {
        assertThatThrownBy(() -> translator.translate(List.of(order("BUY", " ", "1000"))))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> translator.translate(List.of(order("BUY", "A".repeat(101), "1000"))))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> translator.translate(List.of(
                new OrderRequest("BUY", "ALPHA", new BigDecimal("1000"), new BigDecimal("-1")))))
                .isInstanceOf(InvalidRequestException.class);
    }
}
