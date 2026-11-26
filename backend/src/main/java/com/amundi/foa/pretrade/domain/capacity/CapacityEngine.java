package com.amundi.foa.pretrade.domain.capacity;

import com.amundi.foa.pretrade.domain.compliance.ComplianceEngine;
import com.amundi.foa.pretrade.domain.compliance.ComplianceReport;
import com.amundi.foa.pretrade.domain.compliance.Mandate;
import com.amundi.foa.pretrade.domain.model.Benchmark;
import com.amundi.foa.pretrade.domain.model.DomainException;
import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.model.Portfolio;
import com.amundi.foa.pretrade.domain.model.ProposedOrder;
import com.amundi.foa.pretrade.domain.model.Side;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Finds the largest size of a set of orders that a mandate approves, keeping the proportions between legs.
 * <p>
 * Sizes are integer units of 1,000 EUR. The size is not assumed to be monotone: a coarse grid over the feasible
 * range finds the largest approved point, then a bisection refines the gap above it. The search stays within
 * {@code GRID_POINTS + log2(range) + 2} compliance evaluations.
 */
public class CapacityEngine {

    private static final BigDecimal UNIT = BigDecimal.valueOf(1000);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final int GRID_POINTS = 24;
    private static final long MAX_UNITS_FACTOR = 1000;

    private final ComplianceEngine compliance;

    public CapacityEngine(ComplianceEngine compliance) {
        this.compliance = Objects.requireNonNull(compliance, "compliance");
    }

    public CapacityResult search(Portfolio portfolio, Benchmark benchmark, Mandate mandate, List<ProposedOrder> requested) {
        return new Search(portfolio, benchmark, mandate, requested).run();
    }

    private final class Search {

        private final Portfolio portfolio;
        private final Benchmark benchmark;
        private final Mandate mandate;
        private final List<ProposedOrder> requested;
        private final long requestedUnits;
        private final Map<Long, Optional<ComplianceReport>> reports = new HashMap<>();
        private int evaluations;

        Search(Portfolio portfolio, Benchmark benchmark, Mandate mandate, List<ProposedOrder> requested) {
            this.portfolio = portfolio;
            this.benchmark = benchmark;
            this.mandate = mandate;
            this.requested = List.copyOf(requested);
            this.requestedUnits = this.requested.stream().map(ProposedOrder::amount).map(Money::amount)
                    .max(BigDecimal::compareTo).orElse(BigDecimal.ZERO)
                    .divide(UNIT, 0, RoundingMode.DOWN).longValue();
        }

        CapacityResult run() {
            Optional<ComplianceReport> requestedReport = evaluate(requested);
            boolean requestedApproved = requestedReport.map(ComplianceReport::isApproved).orElse(false);
            if (requestedUnits == 0) {
                return belowOneUnit(requestedReport, requestedApproved);
            }
            long ceiling = ceilingUnits();
            long best = requestedApproved ? Math.min(requestedUnits, ceiling) : 0;
            best = Math.max(best, largestApprovedOnGrid(ceiling, best));
            if (best > 0 && best < ceiling) {
                best = refineAbove(best, nextRejectedAbove(best, ceiling));
            }
            if (best <= 0) {
                return new CapacityResult(requested, requestedReport, CapacityStatus.NONE, BigDecimal.ZERO, List.of(),
                        Optional.empty(), evaluations);
            }
            List<ProposedOrder> maximal = ordersAt(best);
            CapacityStatus status = requestedApproved ? CapacityStatus.WITHIN_MANDATE : CapacityStatus.REDUCED;
            return new CapacityResult(requested, requestedReport, status, scalePercent(best), maximal,
                    reportAt(best), evaluations);
        }

        private CapacityResult belowOneUnit(Optional<ComplianceReport> requestedReport, boolean approved) {
            if (!approved) {
                return new CapacityResult(requested, requestedReport, CapacityStatus.NONE, BigDecimal.ZERO, List.of(),
                        Optional.empty(), evaluations);
            }
            return new CapacityResult(requested, requestedReport, CapacityStatus.WITHIN_MANDATE, HUNDRED.setScale(2),
                    requested, requestedReport, evaluations);
        }

        private long largestApprovedOnGrid(long ceiling, long floor) {
            long best = floor;
            for (int step = 1; step <= GRID_POINTS; step++) {
                long units = ceiling * step / GRID_POINTS;
                if (units > best && approvedAt(units)) {
                    best = units;
                }
            }
            return best;
        }

        private long nextRejectedAbove(long approved, long ceiling) {
            for (int step = 1; step <= GRID_POINTS; step++) {
                long units = ceiling * step / GRID_POINTS;
                if (units > approved) {
                    return units;
                }
            }
            return ceiling;
        }

        private long refineAbove(long approved, long rejectedOrCeiling) {
            long low = approved;
            long high = rejectedOrCeiling;
            if (high <= low + 1) {
                return low;
            }
            if (approvedAt(high)) {
                return high;
            }
            while (high - low > 1) {
                long middle = low + (high - low) / 2;
                if (approvedAt(middle)) {
                    low = middle;
                } else {
                    high = middle;
                }
            }
            return low;
        }

        private boolean approvedAt(long units) {
            return reportAt(units).map(ComplianceReport::isApproved).orElse(false);
        }

        private Optional<ComplianceReport> reportAt(long units) {
            return reports.computeIfAbsent(units, key -> evaluate(ordersAt(key)));
        }

        private Optional<ComplianceReport> evaluate(List<ProposedOrder> orders) {
            if (orders.isEmpty()) {
                return Optional.empty();
            }
            try {
                Portfolio shadow = portfolio.apply(orders);
                evaluations++;
                return Optional.of(compliance.check(shadow, benchmark, mandate));
            } catch (DomainException infeasible) {
                return Optional.empty();
            }
        }

        private List<ProposedOrder> ordersAt(long units) {
            List<ProposedOrder> scaled = new ArrayList<>();
            for (ProposedOrder order : requested) {
                BigDecimal thousands = order.amount().amount().multiply(BigDecimal.valueOf(units))
                        .divide(UNIT.multiply(BigDecimal.valueOf(requestedUnits)), 0, RoundingMode.DOWN);
                if (thousands.signum() > 0) {
                    scaled.add(new ProposedOrder(order.side(), order.instrumentId(),
                            new Money(thousands.multiply(UNIT)), order.limitPrice()));
                }
            }
            return scaled;
        }

        private BigDecimal scalePercent(long units) {
            return BigDecimal.valueOf(units).multiply(HUNDRED)
                    .divide(BigDecimal.valueOf(requestedUnits), 2, RoundingMode.HALF_EVEN);
        }

        /**
         * Largest size the holdings and the cash allow, ignoring the mandate.
         */
        private long ceilingUnits() {
            if (requestedUnits <= 0) {
                return 0;
            }
            long ceiling = requestedUnits * MAX_UNITS_FACTOR;
            BigDecimal buys = BigDecimal.ZERO;
            BigDecimal sells = BigDecimal.ZERO;
            for (ProposedOrder order : requested) {
                BigDecimal amount = order.amount().amount();
                if (order.side() == Side.SELL) {
                    sells = sells.add(amount);
                    BigDecimal held = portfolio.marketValueOf(order.instrumentId()).amount();
                    ceiling = Math.min(ceiling, units(held, amount));
                } else {
                    buys = buys.add(amount);
                }
            }
            BigDecimal netBuys = buys.subtract(sells);
            if (netBuys.signum() > 0) {
                ceiling = Math.min(ceiling, units(portfolio.cash().amount(), netBuys));
            }
            return ceiling;
        }

        private long units(BigDecimal available, BigDecimal perRequestedSize) {
            return available.multiply(BigDecimal.valueOf(requestedUnits)).divide(perRequestedSize, 0, RoundingMode.DOWN).longValue();
        }
    }
}
