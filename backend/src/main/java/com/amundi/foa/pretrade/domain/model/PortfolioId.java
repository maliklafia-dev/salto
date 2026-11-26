package com.amundi.foa.pretrade.domain.model;

import java.util.Objects;

public record PortfolioId(String value) {

    public PortfolioId {
        Objects.requireNonNull(value, "value");
        value = value.trim();
        if (value.isEmpty()) {
            throw new IllegalArgumentException("Portfolio id must not be blank");
        }
    }

    public static PortfolioId of(String value) {
        return new PortfolioId(value);
    }

    @Override
    public String toString() {
        return value;
    }
}
