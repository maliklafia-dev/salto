package com.amundi.foa.pretrade.domain.order;

import com.amundi.foa.pretrade.domain.model.InstrumentId;
import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.model.Side;

/**
 * One order line for the dealing desk. {@code limitPrice} is null for a market order.
 */
public record DraftLine(
        Side side,
        InstrumentId instrumentId,
        String instrumentName,
        long quantity,
        Money referencePrice,
        Money estimatedAmount,
        Money limitPrice) {
}
