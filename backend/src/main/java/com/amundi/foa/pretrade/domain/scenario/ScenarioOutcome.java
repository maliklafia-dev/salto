package com.amundi.foa.pretrade.domain.scenario;

import com.amundi.foa.pretrade.domain.compliance.ComplianceReport;
import com.amundi.foa.pretrade.domain.model.ProposedOrder;
import java.util.List;

/**
 * One analysed scenario: its metrics and mandate verdict, or the reason it could not be executed.
 */
public record ScenarioOutcome(String name, List<ProposedOrder> orders, ScenarioMetrics metrics, ComplianceReport report,
                              String failure) {

    public ScenarioOutcome {
        orders = List.copyOf(orders);
    }

    public static ScenarioOutcome failed(String name, List<ProposedOrder> orders, String failure) {
        return new ScenarioOutcome(name, orders, null, null, failure);
    }

    public boolean isFailure() {
        return failure != null;
    }
}
