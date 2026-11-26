package com.amundi.foa.pretrade.domain.simulation;

import com.amundi.foa.pretrade.domain.model.Instrument;
import com.amundi.foa.pretrade.domain.model.Weight;

/**
 * Look-through weight of one underlying instrument before and after the simulated orders, against the benchmark.
 */
public record DriftLine(Instrument instrument, Weight portfolioBefore, Weight portfolioAfter, Weight benchmark) {

    public Weight activeBefore() {
        return portfolioBefore.minus(benchmark);
    }

    public Weight activeAfter() {
        return portfolioAfter.minus(benchmark);
    }

    public Weight change() {
        return portfolioAfter.minus(portfolioBefore);
    }

    public boolean isAffected() {
        return !change().isZero();
    }
}
