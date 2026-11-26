package com.amundi.foa.pretrade.domain.order;

import com.amundi.foa.pretrade.domain.compliance.ComplianceReport;
import com.amundi.foa.pretrade.domain.compliance.RuleResult;
import com.amundi.foa.pretrade.domain.model.Instrument;
import com.amundi.foa.pretrade.domain.model.Money;
import com.amundi.foa.pretrade.domain.model.PortfolioId;
import com.amundi.foa.pretrade.domain.model.ProposedOrder;
import com.amundi.foa.pretrade.domain.port.InstrumentCatalog;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.stream.Collectors;

public class OrderDraftFactory {

    private final InstrumentCatalog catalog;
    private final Clock clock;
    private final Supplier<String> idGenerator;

    public OrderDraftFactory(InstrumentCatalog catalog, Clock clock, Supplier<String> idGenerator) {
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.idGenerator = Objects.requireNonNull(idGenerator, "idGenerator");
    }

    public OrderDraft create(PortfolioId portfolioId, List<ProposedOrder> orders, ComplianceReport report) {
        if (!report.isApproved()) {
            String failed = report.violations().stream().map(RuleResult::code).collect(Collectors.joining(", "));
            throw new ComplianceNotApprovedException(failed);
        }
        List<DraftLine> lines = orders.stream().map(this::line).toList();
        return new OrderDraft(idGenerator.get(), portfolioId, clock.instant(), OrderDraft.DRAFT_STATUS, lines);
    }

    private DraftLine line(ProposedOrder order) {
        Instrument instrument = catalog.get(order.instrumentId());
        Money price = instrument.price();
        long quantity = order.amount().amount().divide(price.amount(), 0, RoundingMode.DOWN).longValueExact();
        return new DraftLine(order.side(), instrument.id(), instrument.name(), quantity, price,
                price.times(BigDecimal.valueOf(quantity)), order.limitPrice());
    }
}
