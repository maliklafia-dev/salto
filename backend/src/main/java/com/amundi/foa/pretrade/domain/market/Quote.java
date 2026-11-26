package com.amundi.foa.pretrade.domain.market;

import com.amundi.foa.pretrade.domain.model.InstrumentId;
import java.math.BigDecimal;
import java.util.Objects;

public record Quote(InstrumentId instrument, BigDecimal price, String currency, Provenance provenance) {

    public Quote {
        Objects.requireNonNull(instrument, "instrument");
        Objects.requireNonNull(provenance, "provenance");
        if (price == null || price.signum() <= 0) {
            throw new IllegalArgumentException("Quote price must be positive");
        }
    }
}
