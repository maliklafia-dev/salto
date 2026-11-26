package com.amundi.foa.pretrade.domain.compliance;

import com.amundi.foa.pretrade.domain.model.Weight;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * UCITS 5/10/40 aggregate leg: issuers above the threshold must together stay within the aggregate limit.
 */
public class LargeExposuresRule implements ComplianceRule {

    private final Weight threshold;
    private final Weight aggregateLimit;

    public LargeExposuresRule(Weight threshold, Weight aggregateLimit) {
        this.threshold = Objects.requireNonNull(threshold, "threshold");
        this.aggregateLimit = Objects.requireNonNull(aggregateLimit, "aggregateLimit");
    }

    @Override
    public String code() {
        return "LARGE_EXPOSURES";
    }

    @Override
    public String description() {
        return "Issuers above " + threshold + " must total at most " + aggregateLimit + " of total assets (UCITS 5/10/40)";
    }

    @Override
    public boolean isSatisfiedBy(ComplianceContext context) {
        return !aggregate(context).isGreaterThan(aggregateLimit);
    }

    @Override
    public String justification(ComplianceContext context) {
        Weight aggregate = aggregate(context);
        String names = large(context).keySet().stream().collect(Collectors.joining(", "));
        String detail = names.isEmpty() ? "no issuer above " + threshold : names;
        return "Issuers above " + threshold + " total " + aggregate + " (" + detail + ") "
                + (aggregate.isGreaterThan(aggregateLimit) ? "exceeding" : "within") + " the " + aggregateLimit + " limit";
    }

    @Override
    public List<RuleParameter> parameters() {
        return List.of(new RuleParameter("largeExposureAggregate", "Aggregate of issuers above " + threshold,
                aggregateLimit.percent(), new BigDecimal("10"), new BigDecimal("100"), BigDecimal.ONE, "%"));
    }

    @Override
    public ComplianceRule withParameters(Map<String, BigDecimal> values) {
        BigDecimal percent = values.get("largeExposureAggregate");
        return percent == null ? this : new LargeExposuresRule(threshold, Weight.ofPercent(percent));
    }

    @Override
    public Optional<RuleGauge> gauge(ComplianceContext context) {
        return Optional.of(RuleGauge.of(code(), "Issuers above " + threshold, aggregate(context).percent(),
                aggregateLimit.percent(), "%"));
    }

    private Map<String, Weight> large(ComplianceContext context) {
        return context.issuerWeights().entrySet().stream()
                .filter(entry -> entry.getValue().isGreaterThan(threshold))
                .sorted(Map.Entry.<String, Weight>comparingByValue().reversed())
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, Weight::plus, java.util.LinkedHashMap::new));
    }

    private Weight aggregate(ComplianceContext context) {
        return large(context).values().stream().reduce(Weight.ZERO, Weight::plus);
    }
}
