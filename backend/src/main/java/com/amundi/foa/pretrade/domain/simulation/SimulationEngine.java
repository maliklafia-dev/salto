package com.amundi.foa.pretrade.domain.simulation;

import com.amundi.foa.pretrade.domain.lookthrough.LookThroughEngine;
import com.amundi.foa.pretrade.domain.model.Benchmark;
import com.amundi.foa.pretrade.domain.model.Instrument;
import com.amundi.foa.pretrade.domain.model.InstrumentId;
import com.amundi.foa.pretrade.domain.model.Portfolio;
import com.amundi.foa.pretrade.domain.model.ProposedOrder;
import com.amundi.foa.pretrade.domain.model.Weight;
import com.amundi.foa.pretrade.domain.port.InstrumentCatalog;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * What-if engine: builds the shadow portfolio and compares look-through weights with the benchmark.
 * Tracking error is ex-ante: sqrt(a' Σ a) with a the active weights and Σ the covariance of the risk model.
 */
public class SimulationEngine {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final BigDecimal HALF = new BigDecimal("0.5");

    private final LookThroughEngine lookThrough;
    private final InstrumentCatalog catalog;
    private final RiskModel riskModel;

    public SimulationEngine(LookThroughEngine lookThrough, InstrumentCatalog catalog, RiskModel riskModel) {
        this.lookThrough = Objects.requireNonNull(lookThrough, "lookThrough");
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.riskModel = Objects.requireNonNull(riskModel, "riskModel");
    }

    public SimulationResult simulate(Portfolio current, Benchmark benchmark, List<ProposedOrder> orders) {
        Portfolio shadow = current.apply(orders);
        Map<InstrumentId, Weight> before = lookThrough.underlyingWeights(current);
        Map<InstrumentId, Weight> after = lookThrough.underlyingWeights(shadow);
        List<DriftLine> drift = universe(benchmark, before, after).stream()
                .map(id -> new DriftLine(catalog.get(id), weightIn(before, id), weightIn(after, id), benchmark.weightOf(id)))
                .sorted(Comparator.comparing((DriftLine line) -> line.activeAfter().abs()).reversed())
                .toList();
        return new SimulationResult(current, shadow, benchmark, orders, drift,
                metrics(before, benchmark), metrics(after, benchmark));
    }

    public RiskMetrics metrics(Portfolio portfolio, Benchmark benchmark) {
        return metrics(lookThrough.underlyingWeights(portfolio), benchmark);
    }

    private RiskMetrics metrics(Map<InstrumentId, Weight> holdings, Benchmark benchmark) {
        List<Instrument> instruments = universe(benchmark, holdings, Map.of()).stream().map(catalog::get).toList();
        BigDecimal[] active = instruments.stream()
                .map(instrument -> weightIn(holdings, instrument.id()).minus(benchmark.weightOf(instrument.id())).fraction())
                .toArray(BigDecimal[]::new);
        BigDecimal variance = BigDecimal.ZERO;
        for (int i = 0; i < instruments.size(); i++) {
            for (int j = 0; j < instruments.size(); j++) {
                variance = variance.add(active[i].multiply(active[j])
                        .multiply(riskModel.covariance(instruments.get(i), instruments.get(j))));
            }
        }
        BigDecimal trackingError = variance.signum() <= 0 ? BigDecimal.ZERO : variance.sqrt(MathContext.DECIMAL64);
        BigDecimal activeShare = Arrays.stream(active).map(BigDecimal::abs).reduce(BigDecimal.ZERO, BigDecimal::add)
                .multiply(HALF);
        return new RiskMetrics(percent(trackingError), percent(activeShare));
    }

    private static Set<InstrumentId> universe(Benchmark benchmark, Map<InstrumentId, Weight> first, Map<InstrumentId, Weight> second) {
        Set<InstrumentId> ids = new LinkedHashSet<>(first.keySet());
        ids.addAll(second.keySet());
        ids.addAll(benchmark.weights().keySet());
        return ids;
    }

    private static Weight weightIn(Map<InstrumentId, Weight> weights, InstrumentId id) {
        return weights.getOrDefault(id, Weight.ZERO);
    }

    private static BigDecimal percent(BigDecimal fraction) {
        return fraction.multiply(HUNDRED).setScale(2, RoundingMode.HALF_EVEN);
    }
}
