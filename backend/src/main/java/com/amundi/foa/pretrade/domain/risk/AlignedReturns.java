package com.amundi.foa.pretrade.domain.risk;

import com.amundi.foa.pretrade.domain.market.DailyClose;
import com.amundi.foa.pretrade.domain.market.PriceHistory;
import com.amundi.foa.pretrade.domain.model.InstrumentId;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Simple daily returns of several instruments on the dates they all share. A return is dated by its second close.
 */
public record AlignedReturns(List<LocalDate> dates, Map<InstrumentId, double[]> returns) {

    public AlignedReturns {
        dates = List.copyOf(dates);
        returns = Map.copyOf(returns);
    }

    public static AlignedReturns of(Collection<PriceHistory> histories) {
        Set<LocalDate> common = null;
        for (PriceHistory history : histories) {
            Set<LocalDate> dates = new TreeSet<>();
            history.closes().forEach(close -> dates.add(close.date()));
            if (common == null) {
                common = dates;
            } else {
                common.retainAll(dates);
            }
        }
        List<LocalDate> closeDates = common == null ? List.of() : new ArrayList<>(common);
        Map<InstrumentId, double[]> returns = new LinkedHashMap<>();
        for (PriceHistory history : histories) {
            Map<LocalDate, Double> byDate = new HashMap<>();
            for (DailyClose close : history.closes()) {
                byDate.put(close.date(), close.close().doubleValue());
            }
            double[] series = new double[Math.max(0, closeDates.size() - 1)];
            for (int index = 1; index < closeDates.size(); index++) {
                double previous = byDate.get(closeDates.get(index - 1));
                series[index - 1] = byDate.get(closeDates.get(index)) / previous - 1;
            }
            returns.put(history.instrument(), series);
        }
        return new AlignedReturns(closeDates.isEmpty() ? List.of() : closeDates.subList(1, closeDates.size()), returns);
    }

    public int observations() {
        return dates.size();
    }

    public double[] weighted(Map<InstrumentId, Double> weights) {
        double[] combined = new double[observations()];
        weights.forEach((instrument, weight) -> {
            double[] series = returns.get(instrument);
            if (series == null) {
                throw new IllegalArgumentException("No returns for " + instrument.value());
            }
            for (int index = 0; index < combined.length; index++) {
                combined[index] += weight * series[index];
            }
        });
        return combined;
    }
}
