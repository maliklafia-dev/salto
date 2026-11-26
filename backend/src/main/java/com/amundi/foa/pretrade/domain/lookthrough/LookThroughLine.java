package com.amundi.foa.pretrade.domain.lookthrough;

import com.amundi.foa.pretrade.domain.model.Instrument;
import com.amundi.foa.pretrade.domain.model.Weight;
import java.util.Objects;
import java.util.Optional;

/**
 * Underlying exposure of the portfolio. {@code viaFund} is the fund held by the portfolio through which
 * the exposure comes, or null for a direct holding.
 */
public record LookThroughLine(Instrument instrument, Weight weight, Instrument viaFund) {

    public LookThroughLine {
        Objects.requireNonNull(instrument, "instrument");
        Objects.requireNonNull(weight, "weight");
    }

    public boolean isDirect() {
        return viaFund == null;
    }

    public Optional<Instrument> fund() {
        return Optional.ofNullable(viaFund);
    }
}
