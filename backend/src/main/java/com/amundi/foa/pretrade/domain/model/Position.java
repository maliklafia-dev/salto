package com.amundi.foa.pretrade.domain.model;

import java.util.Objects;

public record Position(InstrumentId instrumentId, Money marketValue) {

    public Position {
        Objects.requireNonNull(instrumentId, "instrumentId");
        Objects.requireNonNull(marketValue, "marketValue");
        if (!marketValue.isPositive()) {
            throw new IllegalArgumentException("Position " + instrumentId + " must have a positive market value");
        }
    }
}
