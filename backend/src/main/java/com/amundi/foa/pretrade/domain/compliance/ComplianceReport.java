package com.amundi.foa.pretrade.domain.compliance;

import com.amundi.foa.pretrade.domain.model.PortfolioId;
import java.util.List;

public record ComplianceReport(PortfolioId portfolioId, String mandate, ComplianceStatus status, List<RuleResult> results) {

    public ComplianceReport {
        results = List.copyOf(results);
    }

    public static ComplianceReport of(PortfolioId portfolioId, String mandate, List<RuleResult> results) {
        ComplianceStatus status = results.stream().allMatch(RuleResult::passed)
                ? ComplianceStatus.APPROVED
                : ComplianceStatus.REJECTED;
        return new ComplianceReport(portfolioId, mandate, status, results);
    }

    public boolean isApproved() {
        return status == ComplianceStatus.APPROVED;
    }

    public List<RuleResult> violations() {
        return results.stream().filter(result -> !result.passed()).toList();
    }
}
