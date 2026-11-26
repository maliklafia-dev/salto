package com.amundi.foa.pretrade.domain.capacity;

import com.amundi.foa.pretrade.domain.compliance.ComplianceReport;
import com.amundi.foa.pretrade.domain.model.ProposedOrder;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * @param requestedReport verdict on the requested size, empty when the requested orders cannot even be applied
 * @param scalePercent    maximal size as a percentage of the requested size (50 means half of it)
 * @param maximalOrders   the requested orders scaled to the maximal compliant size, empty when status is NONE
 * @param evaluations     number of compliance evaluations performed by the search
 */
public record CapacityResult(List<ProposedOrder> requested, Optional<ComplianceReport> requestedReport,
                             CapacityStatus status, BigDecimal scalePercent, List<ProposedOrder> maximalOrders,
                             Optional<ComplianceReport> maximalReport, int evaluations) {

    public CapacityResult {
        requested = List.copyOf(requested);
        maximalOrders = List.copyOf(maximalOrders);
    }
}
