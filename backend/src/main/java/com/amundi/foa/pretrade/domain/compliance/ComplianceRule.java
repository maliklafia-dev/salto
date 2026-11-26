package com.amundi.foa.pretrade.domain.compliance;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A pre-trade rule is a specification on the compliance context that can also explain its verdict.
 */
public interface ComplianceRule extends Specification<ComplianceContext> {

    String code();

    String description();

    String justification(ComplianceContext context);

    default RuleResult evaluate(ComplianceContext context) {
        return new RuleResult(code(), description(), isSatisfiedBy(context), justification(context));
    }

    /**
     * Limits of this rule that can be overridden in a what-if sandbox. Empty when the rule has none.
     */
    default List<RuleParameter> parameters() {
        return List.of();
    }

    /**
     * Returns a copy of this rule using the given parameter values; keys this rule does not own are ignored.
     */
    default ComplianceRule withParameters(Map<String, BigDecimal> values) {
        return this;
    }

    /**
     * Measured value against the limit for the cockpit, empty when the rule has no numeric limit.
     */
    default Optional<RuleGauge> gauge(ComplianceContext context) {
        return Optional.empty();
    }
}
