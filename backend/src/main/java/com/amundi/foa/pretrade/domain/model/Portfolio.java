package com.amundi.foa.pretrade.domain.model;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Immutable portfolio. Applying orders returns a new shadow portfolio and never mutates this one.
 */
public record Portfolio(PortfolioId id, String name, BenchmarkId benchmarkId, Money cash, List<Position> positions) {

    public Portfolio {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(benchmarkId, "benchmarkId");
        Objects.requireNonNull(cash, "cash");
        positions = List.copyOf(positions);
        if (cash.isNegative()) {
            throw new IllegalArgumentException("Cash must not be negative");
        }
        var seen = new HashSet<InstrumentId>();
        for (Position position : positions) {
            if (!seen.add(position.instrumentId())) {
                throw new IllegalArgumentException("Duplicate position " + position.instrumentId());
            }
        }
    }

    public Money totalValue() {
        return positions.stream().map(Position::marketValue).reduce(cash, Money::plus);
    }

    public Optional<Position> positionOf(InstrumentId instrumentId) {
        return positions.stream().filter(p -> p.instrumentId().equals(instrumentId)).findFirst();
    }

    public Money marketValueOf(InstrumentId instrumentId) {
        return positionOf(instrumentId).map(Position::marketValue).orElse(Money.ZERO);
    }

    public Weight weightOf(InstrumentId instrumentId) {
        return Weight.of(marketValueOf(instrumentId), totalValue());
    }

    public Weight cashWeight() {
        return Weight.of(cash, totalValue());
    }

    /**
     * Applies sells first, then buys funded by the resulting cash. Fails fast when a sell exceeds the holding or
     * when buys exceed the available cash.
     */
    public Portfolio apply(List<ProposedOrder> orders) {
        Map<InstrumentId, Money> values = new LinkedHashMap<>();
        positions.forEach(position -> values.put(position.instrumentId(), position.marketValue()));
        Money remainingCash = cash;
        for (ProposedOrder sell : ordersOf(orders, Side.SELL)) {
            Money held = values.getOrDefault(sell.instrumentId(), Money.ZERO);
            if (sell.amount().isGreaterThan(held)) {
                throw new InsufficientHoldingException(sell.instrumentId(), sell.amount(), held);
            }
            values.put(sell.instrumentId(), held.minus(sell.amount()));
            remainingCash = remainingCash.plus(sell.amount());
        }
        Money buys = ordersOf(orders, Side.BUY).stream().map(ProposedOrder::amount).reduce(Money.ZERO, Money::plus);
        if (buys.isGreaterThan(remainingCash)) {
            throw new InsufficientCashException(buys, remainingCash);
        }
        for (ProposedOrder buy : ordersOf(orders, Side.BUY)) {
            values.merge(buy.instrumentId(), buy.amount(), Money::plus);
        }
        List<Position> shadowPositions = values.entrySet().stream()
                .filter(entry -> entry.getValue().isPositive())
                .map(entry -> new Position(entry.getKey(), entry.getValue()))
                .toList();
        return new Portfolio(id, name, benchmarkId, remainingCash.minus(buys), shadowPositions);
    }

    private static List<ProposedOrder> ordersOf(List<ProposedOrder> orders, Side side) {
        return orders.stream().filter(order -> order.side() == side).toList();
    }
}
