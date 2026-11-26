package com.amundi.foa.pretrade.domain.market;

import com.amundi.foa.pretrade.domain.model.InstrumentId;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Daily closes in ascending date order, one per day.
 */
public record PriceHistory(InstrumentId instrument, List<DailyClose> closes, Provenance provenance) {

    public PriceHistory {
        Objects.requireNonNull(instrument, "instrument");
        Objects.requireNonNull(provenance, "provenance");
        Map<LocalDate, DailyClose> byDate = new TreeMap<>();
        closes.forEach(close -> byDate.put(close.date(), close));
        closes = byDate.values().stream().sorted(Comparator.comparing(DailyClose::date)).toList();
    }

    public int size() {
        return closes.size();
    }

    public DailyClose last() {
        if (closes.isEmpty()) {
            throw new IllegalStateException("Empty price history");
        }
        return closes.get(closes.size() - 1);
    }

    public PriceHistory lastDays(int count) {
        return new PriceHistory(instrument, closes.subList(Math.max(0, closes.size() - count), closes.size()), provenance);
    }
}
