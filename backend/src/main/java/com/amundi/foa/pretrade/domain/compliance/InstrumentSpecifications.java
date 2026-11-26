package com.amundi.foa.pretrade.domain.compliance;

import com.amundi.foa.pretrade.domain.model.ControversialActivity;
import com.amundi.foa.pretrade.domain.model.Instrument;
import com.amundi.foa.pretrade.domain.model.Sector;

public final class InstrumentSpecifications {

    private InstrumentSpecifications() {
    }

    public static Specification<Instrument> involvedIn(ControversialActivity activity) {
        return instrument -> instrument.isInvolvedIn(activity);
    }

    public static Specification<Instrument> domiciledIn(String country) {
        return instrument -> instrument.country().equalsIgnoreCase(country);
    }

    public static Specification<Instrument> inSector(Sector sector) {
        return instrument -> instrument.sector() == sector;
    }
}
