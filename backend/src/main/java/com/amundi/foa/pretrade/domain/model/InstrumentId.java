package com.amundi.foa.pretrade.domain.model;

import java.util.Locale;
import java.util.Objects;

public record InstrumentId(String value) {

    public InstrumentId {
        Objects.requireNonNull(value, "value");
        value = value.trim().toUpperCase(Locale.ROOT);
        if (value.isEmpty()) {
            throw new IllegalArgumentException("Instrument id must not be blank");
        }
    }

    public static InstrumentId of(String value) {
        return new InstrumentId(value);
    }

    @Override
    public String toString() {
        return value;
    }
}
