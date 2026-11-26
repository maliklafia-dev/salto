package com.amundi.foa.pretrade.domain.compliance;

import com.amundi.foa.pretrade.domain.model.Sector;
import com.amundi.foa.pretrade.domain.model.Weight;

/**
 * Look-through sector weight of the portfolio against the benchmark sector weight.
 */
public record SectorDeviation(Sector sector, Weight portfolio, Weight benchmark) {

    public Weight active() {
        return portfolio.minus(benchmark);
    }
}
