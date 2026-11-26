package com.amundi.foa.pretrade.domain.compliance;

import com.amundi.foa.pretrade.domain.model.Sector;
import com.amundi.foa.pretrade.domain.model.Weight;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * No look-through sector may deviate from its benchmark weight by more than the band.
 */
public class SectorDeviationRule implements ComplianceRule {

    private final Weight band;

    public SectorDeviationRule(Weight band) {
        this.band = Objects.requireNonNull(band, "band");
    }

    public Weight band() {
        return band;
    }

    /**
     * Sector gaps of a context, widest first.
     */
    public static List<SectorDeviation> deviations(ComplianceContext context) {
        Map<Sector, Weight> portfolio = context.sectorWeights();
        Map<Sector, Weight> benchmark = context.benchmarkSectorWeights();
        Set<Sector> sectors = EnumSet.noneOf(Sector.class);
        sectors.addAll(portfolio.keySet());
        sectors.addAll(benchmark.keySet());
        return sectors.stream()
                .map(sector -> new SectorDeviation(sector, portfolio.getOrDefault(sector, Weight.ZERO),
                        benchmark.getOrDefault(sector, Weight.ZERO)))
                .sorted(Comparator.comparing((SectorDeviation deviation) -> deviation.active().abs()).reversed())
                .toList();
    }

    @Override
    public String code() {
        return "SECTOR_DEVIATION";
    }

    @Override
    public String description() {
        return "Sector weights must stay within " + band + " of the benchmark";
    }

    @Override
    public boolean isSatisfiedBy(ComplianceContext context) {
        return breaches(context).isEmpty();
    }

    @Override
    public String justification(ComplianceContext context) {
        List<SectorDeviation> breaches = breaches(context);
        if (!breaches.isEmpty()) {
            return breaches.stream()
                    .map(deviation -> deviation.sector().label() + " at " + deviation.active().percent().toPlainString()
                            + " pts vs benchmark")
                    .collect(Collectors.joining(", ")) + " beyond the " + band + " band";
        }
        return deviations(context).stream().findFirst()
                .map(deviation -> "Widest gap " + deviation.sector().label() + " at "
                        + deviation.active().percent().toPlainString() + " pts within the " + band + " band")
                .orElse("No sector exposure");
    }

    @Override
    public List<RuleParameter> parameters() {
        return List.of(new RuleParameter("sectorBand", "Max sector deviation versus benchmark", band.percent(),
                BigDecimal.ONE, new BigDecimal("50"), new BigDecimal("0.5"), "%"));
    }

    @Override
    public ComplianceRule withParameters(Map<String, BigDecimal> values) {
        BigDecimal percent = values.get("sectorBand");
        return percent == null ? this : new SectorDeviationRule(Weight.ofPercent(percent));
    }

    @Override
    public Optional<RuleGauge> gauge(ComplianceContext context) {
        BigDecimal widest = deviations(context).stream().findFirst()
                .map(deviation -> deviation.active().abs().percent()).orElse(BigDecimal.ZERO);
        return Optional.of(RuleGauge.of(code(), "Widest sector gap", widest, band.percent(), "%"));
    }

    private List<SectorDeviation> breaches(ComplianceContext context) {
        return deviations(context).stream().filter(deviation -> deviation.active().abs().isGreaterThan(band)).toList();
    }
}
