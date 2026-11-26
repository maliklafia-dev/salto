package com.amundi.foa.pretrade.domain.risk;

import com.amundi.foa.pretrade.domain.model.Sector;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Market risk figures as fractions of value (0.0123 is 1.23 %), daily unless stated, rounded to six decimals. VaR,
 * CVaR and drawdown are positive losses; stress results are changes in value, negative for a loss.
 */
public record RiskMetrics(int observations, double volatility, double historicalVar95, double historicalVar99,
                          double historicalCvar95, double historicalCvar99, double parametricVar95, double parametricVar99,
                          double parametricVar95TenDays, double parametricVar99TenDays, double beta, double maxDrawdown,
                          Map<StressScenario, Double> stressLosses) {

    public RiskMetrics {
        stressLosses = Map.copyOf(stressLosses);
    }

    public static RiskMetrics compute(double[] portfolio, double[] benchmark, Map<Sector, Double> sectorWeights) {
        Map<StressScenario, Double> stress = new EnumMap<>(StressScenario.class);
        for (StressScenario scenario : StressScenario.values()) {
            stress.put(scenario, round(scenario.loss(sectorWeights)));
        }
        return new RiskMetrics(portfolio.length, round(RiskStatistics.annualisedVolatility(portfolio)),
                round(RiskStatistics.historicalVar(portfolio, 0.95)), round(RiskStatistics.historicalVar(portfolio, 0.99)),
                round(RiskStatistics.historicalCvar(portfolio, 0.95)), round(RiskStatistics.historicalCvar(portfolio, 0.99)),
                round(RiskStatistics.parametricVar(portfolio, 0.95, 1)), round(RiskStatistics.parametricVar(portfolio, 0.99, 1)),
                round(RiskStatistics.parametricVar(portfolio, 0.95, 10)), round(RiskStatistics.parametricVar(portfolio, 0.99, 10)),
                round(RiskStatistics.beta(portfolio, benchmark)), round(RiskStatistics.maxDrawdown(portfolio)), stress);
    }

    static double round(double value) {
        return Math.round(value * 1_000_000d) / 1_000_000d;
    }

    public List<StressScenario> scenarios() {
        return List.of(StressScenario.values());
    }
}
