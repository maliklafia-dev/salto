package com.amundi.foa.pretrade.application.port.in;

import com.amundi.foa.pretrade.domain.model.Benchmark;
import com.amundi.foa.pretrade.domain.model.Instrument;
import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.model.Portfolio;
import com.amundi.foa.pretrade.domain.model.Weight;
import com.amundi.foa.pretrade.domain.simulation.RiskMetrics;
import java.util.List;
import java.util.Map;

public record PortfolioOverview(
        Portfolio portfolio,
        Benchmark benchmark,
        String mandate,
        List<Holding> holdings,
        Map<String, Weight> sectorBreakdown,
        Map<String, Weight> benchmarkSectorBreakdown,
        RiskMetrics riskMetrics) {

    public record Holding(Instrument instrument, Money marketValue, Weight weight, Weight benchmarkWeight) {
    }
}
