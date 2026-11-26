package com.amundi.foa.pretrade.domain.compliance;

import com.amundi.foa.pretrade.domain.lookthrough.LookThroughEngine;
import com.amundi.foa.pretrade.domain.model.Benchmark;
import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.model.Portfolio;
import com.amundi.foa.pretrade.domain.model.Sector;
import com.amundi.foa.pretrade.domain.model.Weight;
import com.amundi.foa.pretrade.domain.port.InstrumentCatalog;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

public class ComplianceEngine {

    private static final int MAX_COCKPIT_ISSUERS = 8;

    private final LookThroughEngine lookThrough;
    private final InstrumentCatalog catalog;

    public ComplianceEngine(LookThroughEngine lookThrough, InstrumentCatalog catalog) {
        this.lookThrough = Objects.requireNonNull(lookThrough, "lookThrough");
        this.catalog = Objects.requireNonNull(catalog, "catalog");
    }

    public ComplianceContext contextOf(Portfolio portfolio, Benchmark benchmark) {
        return new ComplianceContext(portfolio, lookThrough.decompose(portfolio), benchmarkCarbonIntensity(benchmark),
                benchmarkSectorWeights(benchmark));
    }

    public ComplianceReport check(Portfolio portfolio, Benchmark benchmark, Mandate mandate) {
        ComplianceContext context = contextOf(portfolio, benchmark);
        List<RuleResult> results = mandate.rules().stream().map(rule -> rule.evaluate(context)).toList();
        return ComplianceReport.of(portfolio.id(), mandate.name(), results);
    }

    public MandateCockpit cockpit(Portfolio portfolio, Benchmark benchmark, Mandate mandate) {
        ComplianceContext context = contextOf(portfolio, benchmark);
        List<RuleGauge> gauges = mandate.rules().stream().flatMap(rule -> rule.gauge(context).stream()).toList();
        List<IssuerHeadroom> issuers = mandate.findRule(IssuerConcentrationRule.class)
                .map(rule -> issuerHeadrooms(context, rule.limit(), portfolio.totalValue()))
                .orElse(List.of());
        Weight band = mandate.findRule(SectorDeviationRule.class).map(SectorDeviationRule::band).orElse(null);
        return new MandateCockpit(mandate.name(), portfolio.totalValue(), gauges, issuers,
                SectorDeviationRule.deviations(context), band);
    }

    public BigDecimal benchmarkCarbonIntensity(Benchmark benchmark) {
        return benchmark.weights().entrySet().stream()
                .map(entry -> entry.getValue().fraction().multiply(catalog.get(entry.getKey()).carbonIntensity()))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(1, RoundingMode.HALF_EVEN);
    }

    private static List<IssuerHeadroom> issuerHeadrooms(ComplianceContext context, Weight limit, Money totalAssets) {
        return context.issuerWeights().entrySet().stream()
                .map(entry -> {
                    Weight headroom = limit.minus(entry.getValue());
                    return new IssuerHeadroom(entry.getKey(), entry.getValue(), limit, headroom,
                            totalAssets.times(headroom.fraction()));
                })
                .sorted(Comparator.comparing(IssuerHeadroom::headroom))
                .limit(MAX_COCKPIT_ISSUERS)
                .toList();
    }

    private Map<Sector, Weight> benchmarkSectorWeights(Benchmark benchmark) {
        return benchmark.weights().entrySet().stream().collect(Collectors.toMap(
                entry -> catalog.get(entry.getKey()).sector(), Map.Entry::getValue, Weight::plus,
                () -> new EnumMap<>(Sector.class)));
    }
}
