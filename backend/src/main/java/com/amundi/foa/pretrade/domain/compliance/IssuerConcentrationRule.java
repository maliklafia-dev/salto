package com.amundi.foa.pretrade.domain.compliance;

import com.amundi.foa.pretrade.domain.model.Weight;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Caps the weight of any single issuer, direct and look-through combined, as a share of total assets.
 */
public class IssuerConcentrationRule implements ComplianceRule {

    private final Weight limit;

    public IssuerConcentrationRule(Weight limit) {
        this.limit = Objects.requireNonNull(limit, "limit");
    }

    public Weight limit() {
        return limit;
    }

    @Override
    public List<RuleParameter> parameters() {
        return List.of(new RuleParameter("issuerLimit", "Max weight per issuer", limit.percent(), new BigDecimal("1"),
                new BigDecimal("100"), new BigDecimal("0.5"), "%"));
    }

    @Override
    public ComplianceRule withParameters(Map<String, BigDecimal> values) {
        BigDecimal percent = values.get("issuerLimit");
        return percent == null ? this : new IssuerConcentrationRule(Weight.ofPercent(percent));
    }

    @Override
    public Optional<RuleGauge> gauge(ComplianceContext context) {
        BigDecimal largest = largest(context).map(entry -> entry.getValue().percent()).orElse(BigDecimal.ZERO);
        return Optional.of(RuleGauge.of(code(), "Largest issuer", largest, limit.percent(), "%"));
    }

    @Override
    public String code() {
        return "ISSUER_CONCENTRATION";
    }

    @Override
    public String description() {
        return "Single issuer weight must not exceed " + limit + " of total assets (look-through)";
    }

    @Override
    public boolean isSatisfiedBy(ComplianceContext context) {
        return breaches(context).isEmpty();
    }

    @Override
    public String justification(ComplianceContext context) {
        List<Map.Entry<String, Weight>> breaches = breaches(context);
        if (!breaches.isEmpty()) {
            return breaches.stream()
                    .map(entry -> entry.getKey() + " at " + entry.getValue())
                    .collect(Collectors.joining(", ")) + " exceeds the " + limit + " limit";
        }
        return largest(context)
                .map(entry -> "Largest issuer " + entry.getKey() + " at " + entry.getValue() + " within the " + limit + " limit")
                .orElse("No issuer held");
    }

    private List<Map.Entry<String, Weight>> breaches(ComplianceContext context) {
        return sortedIssuers(context).filter(entry -> entry.getValue().isGreaterThan(limit)).toList();
    }

    private Optional<Map.Entry<String, Weight>> largest(ComplianceContext context) {
        return sortedIssuers(context).findFirst();
    }

    private static Stream<Map.Entry<String, Weight>> sortedIssuers(ComplianceContext context) {
        return context.issuerWeights().entrySet().stream().sorted(Map.Entry.<String, Weight>comparingByValue().reversed());
    }
}
