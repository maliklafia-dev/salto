package com.amundi.foa.pretrade.domain.compliance;

import com.amundi.foa.pretrade.domain.model.DomainException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public record Mandate(String name, List<ComplianceRule> rules) {

    public Mandate {
        Objects.requireNonNull(name, "name");
        rules = List.copyOf(rules);
    }

    /**
     * Every editable parameter of every rule, in rule order.
     */
    public List<RuleParameter> parameters() {
        return rules.stream().flatMap(rule -> rule.parameters().stream()).toList();
    }

    /**
     * Returns a new mandate whose rules use the overridden limits. This mandate is left unchanged.
     */
    public Mandate withOverrides(MandateOverrides overrides) {
        if (overrides.isEmpty()) {
            return this;
        }
        List<RuleParameter> parameters = parameters();
        overrides.values().forEach((key, value) -> validate(parameters, key, value));
        return new Mandate(name, rules.stream().map(rule -> rule.withParameters(overrides.values())).toList());
    }

    public <T extends ComplianceRule> Optional<T> findRule(Class<T> type) {
        return rules.stream().filter(type::isInstance).map(type::cast).findFirst();
    }

    private static void validate(List<RuleParameter> parameters, String key, BigDecimal value) {
        RuleParameter parameter = parameters.stream().filter(candidate -> candidate.key().equals(key)).findFirst()
                .orElseThrow(() -> new DomainException("Unknown mandate parameter '" + key + "'"));
        if (value == null || !parameter.accepts(value)) {
            throw new DomainException("Parameter " + key + " must be between " + parameter.min().toPlainString() + " and "
                    + parameter.max().toPlainString() + " " + parameter.unit());
        }
    }
}
