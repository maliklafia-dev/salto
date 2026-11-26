package com.amundi.foa.pretrade.domain.simulation;

import com.amundi.foa.pretrade.domain.model.Instrument;
import java.math.BigDecimal;

/**
 * Simplified covariance model for the POC: instrument volatilities with a constant correlation inside a
 * sector and a lower one across sectors.
 */
public class SectorCorrelationRiskModel implements RiskModel {

    private final BigDecimal sameSectorCorrelation;
    private final BigDecimal crossSectorCorrelation;

    public SectorCorrelationRiskModel(BigDecimal sameSectorCorrelation, BigDecimal crossSectorCorrelation) {
        this.sameSectorCorrelation = sameSectorCorrelation;
        this.crossSectorCorrelation = crossSectorCorrelation;
    }

    public static SectorCorrelationRiskModel standard() {
        return new SectorCorrelationRiskModel(new BigDecimal("0.75"), new BigDecimal("0.45"));
    }

    @Override
    public BigDecimal covariance(Instrument first, Instrument second) {
        BigDecimal correlation = first.id().equals(second.id())
                ? BigDecimal.ONE
                : first.sector() == second.sector() ? sameSectorCorrelation : crossSectorCorrelation;
        return correlation.multiply(first.volatility()).multiply(second.volatility());
    }
}
