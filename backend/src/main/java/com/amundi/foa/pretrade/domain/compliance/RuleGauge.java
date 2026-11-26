package com.amundi.foa.pretrade.domain.compliance;

import java.math.BigDecimal;

/**
 * Measured value of a rule against its limit, in the unit of the rule.
 */
public record RuleGauge(String code, String label, BigDecimal current, BigDecimal limit, String unit, GaugeStatus status) {

    private static final BigDecimal WATCH_THRESHOLD = new BigDecimal("0.9");

    public static RuleGauge of(String code, String label, BigDecimal current, BigDecimal limit, String unit) {
        return new RuleGauge(code, label, current, limit, unit, statusOf(current, limit));
    }

    private static GaugeStatus statusOf(BigDecimal current, BigDecimal limit) {
        if (current.compareTo(limit) > 0) {
            return GaugeStatus.BREACH;
        }
        return current.compareTo(limit.multiply(WATCH_THRESHOLD)) >= 0 && limit.signum() > 0 ? GaugeStatus.WATCH : GaugeStatus.OK;
    }
}
