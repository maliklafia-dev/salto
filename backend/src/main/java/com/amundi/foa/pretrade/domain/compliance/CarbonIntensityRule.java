package com.amundi.foa.pretrade.domain.compliance;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The weighted average carbon intensity of the portfolio must stay at or below a share of the benchmark one.
 * The default ceiling is the benchmark itself (100%).
 */
public class CarbonIntensityRule implements ComplianceRule {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final String UNIT = "tCO2e/M EUR revenue";

    private final BigDecimal ceilingPercent;

    public CarbonIntensityRule() {
        this(HUNDRED);
    }

    public CarbonIntensityRule(BigDecimal ceilingPercent) {
        this.ceilingPercent = Objects.requireNonNull(ceilingPercent, "ceilingPercent");
    }

    @Override
    public String code() {
        return "CARBON_INTENSITY";
    }

    @Override
    public String description() {
        return isBenchmarkCeiling()
                ? "Weighted carbon intensity must stay at or below the benchmark"
                : "Weighted carbon intensity must stay at or below " + ceilingPercent.stripTrailingZeros().toPlainString()
                        + "% of the benchmark";
    }

    @Override
    public boolean isSatisfiedBy(ComplianceContext context) {
        return context.carbonIntensity().compareTo(ceiling(context)) <= 0;
    }

    @Override
    public String justification(ComplianceContext context) {
        String base = "Portfolio " + context.carbonIntensity().toPlainString() + " vs benchmark "
                + context.benchmarkCarbonIntensity().toPlainString() + " tCO2e per M EUR revenue";
        return isBenchmarkCeiling() ? base : base + " (ceiling " + ceiling(context).toPlainString() + ")";
    }

    @Override
    public List<RuleParameter> parameters() {
        return List.of(new RuleParameter("carbonCeiling", "Carbon ceiling versus benchmark", ceilingPercent,
                new BigDecimal("10"), new BigDecimal("200"), new BigDecimal("5"), "% of benchmark"));
    }

    @Override
    public ComplianceRule withParameters(Map<String, BigDecimal> values) {
        BigDecimal percent = values.get("carbonCeiling");
        return percent == null ? this : new CarbonIntensityRule(percent);
    }

    @Override
    public Optional<RuleGauge> gauge(ComplianceContext context) {
        return Optional.of(RuleGauge.of(code(), "Carbon intensity", context.carbonIntensity(), ceiling(context), UNIT));
    }

    private BigDecimal ceiling(ComplianceContext context) {
        return context.benchmarkCarbonIntensity().multiply(ceilingPercent).divide(HUNDRED, 1, RoundingMode.HALF_EVEN);
    }

    private boolean isBenchmarkCeiling() {
        return ceilingPercent.compareTo(HUNDRED) == 0;
    }
}
