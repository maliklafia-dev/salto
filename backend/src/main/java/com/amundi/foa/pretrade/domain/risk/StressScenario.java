package com.amundi.foa.pretrade.domain.risk;

import com.amundi.foa.pretrade.domain.model.Sector;
import java.util.EnumMap;
import java.util.Map;

/**
 * Sector shocks of the standard stress scenarios (proof of concept assumptions, fractions of value). Sectors not
 * listed take the default shock of the scenario.
 */
public enum StressScenario {
    RATES_UP_100BP(-0.02, Map.of(Sector.FINANCIALS, 0.03, Sector.REAL_ESTATE, -0.08, Sector.UTILITIES, -0.05,
            Sector.INFORMATION_TECHNOLOGY, -0.06)),
    OIL_UP_30PCT(-0.01, Map.of(Sector.ENERGY, 0.12, Sector.MATERIALS, 0.02, Sector.INDUSTRIALS, -0.03,
            Sector.CONSUMER_DISCRETIONARY, -0.04)),
    EQUITIES_DOWN_20PCT(-0.20, Map.of()),
    EUROPEAN_ENERGY_SHOCK(-0.03, Map.of(Sector.ENERGY, 0.08, Sector.UTILITIES, -0.10, Sector.MATERIALS, -0.08,
            Sector.INDUSTRIALS, -0.06, Sector.CONSUMER_DISCRETIONARY, -0.05));

    private final double defaultShock;
    private final Map<Sector, Double> shocks;

    StressScenario(double defaultShock, Map<Sector, Double> shocks) {
        this.defaultShock = defaultShock;
        this.shocks = new EnumMap<>(Sector.class);
        this.shocks.putAll(shocks);
    }

    public double shock(Sector sector) {
        return shocks.getOrDefault(sector, defaultShock);
    }

    public double loss(Map<Sector, Double> sectorWeights) {
        double total = 0;
        for (Map.Entry<Sector, Double> entry : sectorWeights.entrySet()) {
            total += entry.getValue() * shock(entry.getKey());
        }
        return total;
    }
}
