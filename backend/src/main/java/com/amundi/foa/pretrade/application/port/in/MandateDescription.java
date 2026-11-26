package com.amundi.foa.pretrade.application.port.in;

import com.amundi.foa.pretrade.domain.compliance.RuleParameter;
import java.util.List;

/**
 * A mandate as the portfolio manager reads it: its rules and the limits that can be changed in the sandbox.
 */
public record MandateDescription(String name, List<Rule> rules) {

    public MandateDescription {
        rules = List.copyOf(rules);
    }

    public record Rule(String code, String description, List<RuleParameter> parameters) {

        public Rule {
            parameters = List.copyOf(parameters);
        }
    }
}
