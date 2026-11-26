package com.amundi.foa.pretrade.domain.compliance;

import com.amundi.foa.pretrade.domain.model.Instrument;
import com.amundi.foa.pretrade.domain.lookthrough.LookThroughLine;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Forbids any look-through exposure to instruments matching the excluded specification.
 */
public class ExclusionRule implements ComplianceRule {

    private final String code;
    private final String description;
    private final Specification<Instrument> excluded;

    public ExclusionRule(String code, String description, Specification<Instrument> excluded) {
        this.code = Objects.requireNonNull(code, "code");
        this.description = Objects.requireNonNull(description, "description");
        this.excluded = Objects.requireNonNull(excluded, "excluded");
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String description() {
        return description;
    }

    @Override
    public boolean isSatisfiedBy(ComplianceContext context) {
        return offenders(context).isEmpty();
    }

    @Override
    public String justification(ComplianceContext context) {
        List<LookThroughLine> offenders = offenders(context);
        if (offenders.isEmpty()) {
            return "No excluded instrument in the look-through holdings";
        }
        return "Excluded exposure: " + offenders.stream().map(ExclusionRule::describe).collect(Collectors.joining(", "));
    }

    private List<LookThroughLine> offenders(ComplianceContext context) {
        return context.holdings().stream()
                .filter(line -> line.weight().isPositive() && excluded.isSatisfiedBy(line.instrument()))
                .sorted(Comparator.comparing(LookThroughLine::weight).reversed())
                .toList();
    }

    private static String describe(LookThroughLine line) {
        String origin = line.fund().map(fund -> "via " + fund.name()).orElse("direct");
        return line.instrument().name() + " " + line.weight() + " (" + origin + ")";
    }
}
