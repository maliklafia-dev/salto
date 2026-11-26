package com.amundi.foa.pretrade.domain.market;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

public record DailyClose(LocalDate date, BigDecimal close) {

    public DailyClose {
        Objects.requireNonNull(date, "date");
        if (close == null || close.signum() <= 0) {
            throw new IllegalArgumentException("Close must be positive");
        }
    }
}
