package com.amundi.foa.pretrade.domain.model;

import java.util.Objects;
import java.util.Optional;

/**
 * Virtual order expressed as a cash amount. The limit price is optional and may be null.
 */
public record ProposedOrder(Side side, InstrumentId instrumentId, Money amount, Money limitPrice) {

    public ProposedOrder {
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(instrumentId, "instrumentId");
        Objects.requireNonNull(amount, "amount");
        if (!amount.isPositive()) {
            throw new IllegalArgumentException("Order amount must be positive");
        }
        if (limitPrice != null && !limitPrice.isPositive()) {
            throw new IllegalArgumentException("Limit price must be positive");
        }
    }

    public static ProposedOrder buy(InstrumentId instrumentId, Money amount) {
        return new ProposedOrder(Side.BUY, instrumentId, amount, null);
    }

    public static ProposedOrder sell(InstrumentId instrumentId, Money amount) {
        return new ProposedOrder(Side.SELL, instrumentId, amount, null);
    }

    public Optional<Money> limit() {
        return Optional.ofNullable(limitPrice);
    }
}
