package com.amundi.foa.pretrade.domain.compliance;

import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.model.Weight;
import java.util.List;

/**
 * How much of each mandate limit a portfolio consumes. {@code sectorBand} is null when the mandate has no
 * sector deviation rule.
 */
public record MandateCockpit(String mandate, Money totalAssets, List<RuleGauge> gauges, List<IssuerHeadroom> issuers,
                             List<SectorDeviation> sectors, Weight sectorBand) {

    public MandateCockpit {
        gauges = List.copyOf(gauges);
        issuers = List.copyOf(issuers);
        sectors = List.copyOf(sectors);
    }
}
