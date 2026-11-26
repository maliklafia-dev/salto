package com.amundi.foa.pretrade.domain.compliance;

import java.math.BigDecimal;

/**
 * One limit of a rule that a manager may change in a what-if sandbox, within a bounded range.
 *
 * @param key  stable identifier used by overrides
 * @param unit display unit, for example "%" or "% of benchmark"
 */
public record RuleParameter(String key, String label, BigDecimal value, BigDecimal min, BigDecimal max,
                            BigDecimal step, String unit) {

    public boolean accepts(BigDecimal candidate) {
        return candidate.compareTo(min) >= 0 && candidate.compareTo(max) <= 0;
    }
}
