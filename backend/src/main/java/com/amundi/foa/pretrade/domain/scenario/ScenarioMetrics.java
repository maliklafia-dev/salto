package com.amundi.foa.pretrade.domain.scenario;

import com.amundi.foa.pretrade.domain.model.Weight;
import java.math.BigDecimal;

/**
 * Figures a manager compares between portfolio states. Carbon intensity is in tCO2e per M EUR revenue.
 */
public record ScenarioMetrics(BigDecimal trackingErrorPercent, BigDecimal activeSharePercent, BigDecimal carbonIntensity,
                              String largestIssuer, Weight largestIssuerWeight, Weight cashWeight, BigDecimal turnoverPercent) {
}
