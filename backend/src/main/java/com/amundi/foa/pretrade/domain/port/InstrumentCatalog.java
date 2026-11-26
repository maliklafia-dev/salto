package com.amundi.foa.pretrade.domain.port;

import com.amundi.foa.pretrade.domain.model.FundHoldings;
import com.amundi.foa.pretrade.domain.model.Instrument;
import com.amundi.foa.pretrade.domain.model.InstrumentId;
import com.amundi.foa.pretrade.domain.model.UnknownInstrumentException;
import java.util.List;
import java.util.Optional;

public interface InstrumentCatalog {

    Optional<Instrument> findById(InstrumentId id);

    List<Instrument> all();

    Optional<FundHoldings> holdingsOf(InstrumentId fundId);

    default Instrument get(InstrumentId id) {
        return findById(id).orElseThrow(() -> new UnknownInstrumentException(id.value()));
    }
}
