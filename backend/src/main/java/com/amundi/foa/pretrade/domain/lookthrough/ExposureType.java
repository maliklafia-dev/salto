package com.amundi.foa.pretrade.domain.lookthrough;

import com.amundi.foa.pretrade.domain.model.Instrument;
import java.util.function.Function;

public enum ExposureType {
    COUNTRY(Instrument::country),
    SECTOR(instrument -> instrument.sector().name()),
    CURRENCY(Instrument::currency),
    ISSUER(Instrument::issuer);

    private final Function<Instrument, String> key;

    ExposureType(Function<Instrument, String> key) {
        this.key = key;
    }

    public String keyOf(Instrument instrument) {
        return key.apply(instrument);
    }

    public boolean matches(Instrument instrument, String value) {
        return keyOf(instrument).equalsIgnoreCase(value);
    }
}
