package com.amundi.foa.pretrade.domain.compliance;

import com.amundi.foa.pretrade.domain.lookthrough.LookThroughLine;
import com.amundi.foa.pretrade.domain.model.Portfolio;
import com.amundi.foa.pretrade.domain.model.Sector;
import com.amundi.foa.pretrade.domain.model.Weight;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Everything a rule needs to judge a (simulated) portfolio: its look-through holdings and benchmark references.
 *
 * @param benchmarkCarbonIntensity weighted average carbon intensity of the benchmark, tCO2e per M EUR revenue
 */
public record ComplianceContext(Portfolio portfolio, List<LookThroughLine> holdings, BigDecimal benchmarkCarbonIntensity,
                                Map<Sector, Weight> benchmarkSectorWeights) {

    public ComplianceContext {
        Objects.requireNonNull(portfolio, "portfolio");
        Objects.requireNonNull(benchmarkCarbonIntensity, "benchmarkCarbonIntensity");
        holdings = List.copyOf(holdings);
        benchmarkSectorWeights = Map.copyOf(benchmarkSectorWeights);
    }

    public ComplianceContext(Portfolio portfolio, List<LookThroughLine> holdings, BigDecimal benchmarkCarbonIntensity) {
        this(portfolio, holdings, benchmarkCarbonIntensity, Map.of());
    }

    /**
     * Look-through weight per sector as a share of total assets (cash excluded).
     */
    public Map<Sector, Weight> sectorWeights() {
        return holdings.stream().collect(Collectors.toMap(
                line -> line.instrument().sector(), LookThroughLine::weight, Weight::plus, () -> new EnumMap<>(Sector.class)));
    }

    public Map<String, Weight> issuerWeights() {
        return holdings.stream().collect(Collectors.toMap(
                line -> line.instrument().issuer(), LookThroughLine::weight, Weight::plus, LinkedHashMap::new));
    }

    /**
     * Weighted average carbon intensity of the invested part of the portfolio (cash excluded).
     */
    public BigDecimal carbonIntensity() {
        BigDecimal invested = holdings.stream().map(line -> line.weight().fraction()).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (invested.signum() == 0) {
            return BigDecimal.ZERO.setScale(1);
        }
        BigDecimal weighted = holdings.stream()
                .map(line -> line.weight().fraction().multiply(line.instrument().carbonIntensity()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return weighted.divide(invested, 1, RoundingMode.HALF_EVEN);
    }
}
