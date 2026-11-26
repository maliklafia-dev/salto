package com.amundi.foa.pretrade.domain.model;

import java.util.Objects;

public record BenchmarkId(String value) {

    public BenchmarkId {
        Objects.requireNonNull(value, "value");
        if (value.isBlank()) {
            throw new IllegalArgumentException("Benchmark id must not be blank");
        }
    }

    public static BenchmarkId of(String value) {
        return new BenchmarkId(value);
    }
}
