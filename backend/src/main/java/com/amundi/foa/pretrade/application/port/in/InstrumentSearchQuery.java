package com.amundi.foa.pretrade.application.port.in;

import com.amundi.foa.pretrade.domain.model.Instrument;
import java.util.List;

public interface InstrumentSearchQuery {

    /**
     * Instruments whose ticker, name or issuer contains the text, at most {@code PortfolioCatalogService.MAX_RESULTS}.
     */
    List<Instrument> search(String text);
}
