package com.amundi.foa.pretrade.infrastructure.web;

import com.amundi.foa.pretrade.application.port.in.OrderRequest;
import com.amundi.foa.pretrade.domain.compliance.MandateOverrides;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Orders to evaluate, with optional what-if changes of mandate limits (never applied to order drafts).
 */
public record OrdersRequest(List<OrderRequest> orders, Map<String, BigDecimal> overrides) {

    public OrdersRequest(List<OrderRequest> orders) {
        this(orders, null);
    }

    public MandateOverrides mandateOverrides() {
        return MandateOverrides.of(overrides);
    }
}
