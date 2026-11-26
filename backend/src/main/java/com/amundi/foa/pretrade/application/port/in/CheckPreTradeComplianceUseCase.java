package com.amundi.foa.pretrade.application.port.in;

import com.amundi.foa.pretrade.domain.compliance.ComplianceReport;
import com.amundi.foa.pretrade.domain.compliance.MandateOverrides;
import java.util.List;

public interface CheckPreTradeComplianceUseCase {

    default ComplianceReport check(String portfolioId, List<OrderRequest> orders) {
        return check(portfolioId, orders, MandateOverrides.none());
    }

    /**
     * Checks the orders against the mandate with some limits changed. For what-if only: drafts never use it.
     */
    ComplianceReport check(String portfolioId, List<OrderRequest> orders, MandateOverrides overrides);
}
