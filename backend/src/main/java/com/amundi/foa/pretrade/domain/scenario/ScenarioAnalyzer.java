package com.amundi.foa.pretrade.domain.scenario;

import com.amundi.foa.pretrade.domain.compliance.ComplianceContext;
import com.amundi.foa.pretrade.domain.compliance.ComplianceEngine;
import com.amundi.foa.pretrade.domain.compliance.Mandate;
import com.amundi.foa.pretrade.domain.model.Benchmark;
import com.amundi.foa.pretrade.domain.model.DomainException;
import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.model.Portfolio;
import com.amundi.foa.pretrade.domain.model.ProposedOrder;
import com.amundi.foa.pretrade.domain.model.Weight;
import com.amundi.foa.pretrade.domain.simulation.RiskMetrics;
import com.amundi.foa.pretrade.domain.simulation.SimulationEngine;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Summarises a portfolio state, or the state reached after a set of orders, with the figures used to compare
 * scenarios and the verdict of the mandate.
 */
public class ScenarioAnalyzer {

    public static final String BASELINE_NAME = "Current portfolio";
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final BigDecimal TWO = BigDecimal.valueOf(2);

    private final SimulationEngine simulation;
    private final ComplianceEngine compliance;

    public ScenarioAnalyzer(SimulationEngine simulation, ComplianceEngine compliance) {
        this.simulation = Objects.requireNonNull(simulation, "simulation");
        this.compliance = Objects.requireNonNull(compliance, "compliance");
    }

    public ScenarioOutcome baseline(Portfolio portfolio, Benchmark benchmark, Mandate mandate) {
        return outcome(BASELINE_NAME, List.of(), portfolio, portfolio, benchmark, mandate);
    }

    public ScenarioOutcome analyze(String name, Portfolio portfolio, Benchmark benchmark, Mandate mandate,
                                   List<ProposedOrder> orders) {
        try {
            return outcome(name, orders, portfolio, portfolio.apply(orders), benchmark, mandate);
        } catch (DomainException notExecutable) {
            return ScenarioOutcome.failed(name, orders, notExecutable.getMessage());
        }
    }

    private ScenarioOutcome outcome(String name, List<ProposedOrder> orders, Portfolio current, Portfolio shadow,
                                    Benchmark benchmark, Mandate mandate) {
        ComplianceContext context = compliance.contextOf(shadow, benchmark);
        RiskMetrics risk = simulation.metrics(shadow, benchmark);
        Map.Entry<String, Weight> largest = context.issuerWeights().entrySet().stream()
                .max(Map.Entry.comparingByValue()).orElse(Map.entry("-", Weight.ZERO));
        ScenarioMetrics metrics = new ScenarioMetrics(risk.trackingErrorPercent(), risk.activeSharePercent(),
                context.carbonIntensity(), largest.getKey(), largest.getValue(), shadow.cashWeight(),
                turnoverPercent(orders, current.totalValue()));
        return new ScenarioOutcome(name, orders, metrics, compliance.check(shadow, benchmark, mandate), null);
    }

    private static BigDecimal turnoverPercent(List<ProposedOrder> orders, Money totalAssets) {
        BigDecimal gross = orders.stream().map(order -> order.amount().amount()).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (totalAssets.isZero()) {
            return BigDecimal.ZERO.setScale(2);
        }
        return gross.divide(TWO).multiply(HUNDRED).divide(totalAssets.amount(), 2, RoundingMode.HALF_EVEN);
    }
}
