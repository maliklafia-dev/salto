package com.amundi.foa.pretrade.application.service;

import com.amundi.foa.pretrade.application.port.in.FindMaxCompliantSizeUseCase;
import com.amundi.foa.pretrade.application.port.in.OrderRequest;
import com.amundi.foa.pretrade.domain.audit.AuditAction;
import com.amundi.foa.pretrade.domain.capacity.CapacityEngine;
import com.amundi.foa.pretrade.domain.capacity.CapacityResult;
import com.amundi.foa.pretrade.domain.compliance.MandateOverrides;
import java.util.List;
import java.util.Objects;

public class CapacityService implements FindMaxCompliantSizeUseCase {

    private final PreTradeContextLoader contextLoader;
    private final OrderRequestTranslator translator;
    private final CapacityEngine capacity;
    private final AuditTrail audit;

    public CapacityService(PreTradeContextLoader contextLoader, OrderRequestTranslator translator, CapacityEngine capacity) {
        this(contextLoader, translator, capacity, AuditTrail.disabled());
    }

    public CapacityService(PreTradeContextLoader contextLoader, OrderRequestTranslator translator, CapacityEngine capacity,
                           AuditTrail audit) {
        this.contextLoader = Objects.requireNonNull(contextLoader, "contextLoader");
        this.translator = Objects.requireNonNull(translator, "translator");
        this.capacity = Objects.requireNonNull(capacity, "capacity");
        this.audit = Objects.requireNonNull(audit, "audit");
    }

    @Override
    public CapacityResult findMax(String portfolioId, List<OrderRequest> orders, MandateOverrides overrides) {
        PreTradeContext context = contextLoader.load(portfolioId);
        CapacityResult result = capacity.search(context.portfolio(), context.benchmark(),
                context.mandate().withOverrides(overrides), translator.translate(orders));
        audit.record(AuditAction.CAPACITY_SEARCH, portfolioId, result.status().name(),
                overrides != null && !overrides.isEmpty(),
                "Largest compliant size: " + result.scalePercent().stripTrailingZeros().toPlainString() + "% of the requested orders",
                AuditTrail.describe(orders));
        return result;
    }
}
