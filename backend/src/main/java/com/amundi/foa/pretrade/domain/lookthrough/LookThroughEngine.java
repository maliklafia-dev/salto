package com.amundi.foa.pretrade.domain.lookthrough;

import com.amundi.foa.pretrade.domain.model.FundHoldings;
import com.amundi.foa.pretrade.domain.model.Instrument;
import com.amundi.foa.pretrade.domain.model.InstrumentId;
import com.amundi.foa.pretrade.domain.model.Portfolio;
import com.amundi.foa.pretrade.domain.model.Position;
import com.amundi.foa.pretrade.domain.model.Weight;
import com.amundi.foa.pretrade.domain.port.InstrumentCatalog;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Replaces every fund held by its constituents, recursively, so that exposures and rules see the real
 * underlying instruments. Weights are expressed as a share of the portfolio total assets.
 */
public class LookThroughEngine {

    public static final int MAX_DEPTH = 3;

    private final InstrumentCatalog catalog;

    public LookThroughEngine(InstrumentCatalog catalog) {
        this.catalog = Objects.requireNonNull(catalog, "catalog");
    }

    public List<LookThroughLine> decompose(Portfolio portfolio) {
        List<LookThroughLine> lines = new ArrayList<>();
        for (Position position : portfolio.positions()) {
            Instrument held = catalog.get(position.instrumentId());
            Weight weight = portfolio.weightOf(position.instrumentId());
            Instrument viaFund = held.isFund() ? held : null;
            expand(held, weight, viaFund, 0, lines);
        }
        return lines;
    }

    private void expand(Instrument instrument, Weight weight, Instrument viaFund, int depth, List<LookThroughLine> lines) {
        Optional<FundHoldings> holdings = instrument.isFund() && depth < MAX_DEPTH
                ? catalog.holdingsOf(instrument.id())
                : Optional.empty();
        if (holdings.isEmpty()) {
            lines.add(new LookThroughLine(instrument, weight, viaFund));
            return;
        }
        holdings.get().constituents().forEach((constituentId, constituentWeight) ->
                expand(catalog.get(constituentId), weight.times(constituentWeight), viaFund, depth + 1, lines));
    }

    public Map<InstrumentId, Weight> underlyingWeights(Portfolio portfolio) {
        return sumBy(decompose(portfolio), line -> line.instrument().id());
    }

    public ExposureReport exposure(Portfolio portfolio, ExposureType type, String value) {
        List<LookThroughLine> contributions = decompose(portfolio).stream()
                .filter(line -> type.matches(line.instrument(), value))
                .sorted(Comparator.comparing(LookThroughLine::weight).reversed())
                .toList();
        Weight direct = total(contributions.stream().filter(LookThroughLine::isDirect).toList());
        Weight total = total(contributions);
        return new ExposureReport(type, value, total, direct, total.minus(direct), contributions);
    }

    public Map<String, Weight> breakdown(Portfolio portfolio, ExposureType type) {
        return sumBy(decompose(portfolio), line -> type.keyOf(line.instrument()));
    }

    private static <K> Map<K, Weight> sumBy(List<LookThroughLine> lines, Function<LookThroughLine, K> key) {
        Map<K, Weight> sums = lines.stream()
                .collect(Collectors.toMap(key, LookThroughLine::weight, Weight::plus, LinkedHashMap::new));
        return sums.entrySet().stream()
                .sorted(Map.Entry.<K, Weight>comparingByValue().reversed())
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (a, b) -> a, LinkedHashMap::new));
    }

    private static Weight total(List<LookThroughLine> lines) {
        return lines.stream().map(LookThroughLine::weight).reduce(Weight.ZERO, Weight::plus);
    }
}
