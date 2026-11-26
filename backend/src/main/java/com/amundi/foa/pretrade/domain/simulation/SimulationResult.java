package com.amundi.foa.pretrade.domain.simulation;

import com.amundi.foa.pretrade.domain.model.Benchmark;
import com.amundi.foa.pretrade.domain.model.Portfolio;
import com.amundi.foa.pretrade.domain.model.ProposedOrder;
import java.util.List;

public record SimulationResult(
        Portfolio current,
        Portfolio shadow,
        Benchmark benchmark,
        List<ProposedOrder> orders,
        List<DriftLine> drift,
        RiskMetrics before,
        RiskMetrics after) {

    public SimulationResult {
        orders = List.copyOf(orders);
        drift = List.copyOf(drift);
    }
}
