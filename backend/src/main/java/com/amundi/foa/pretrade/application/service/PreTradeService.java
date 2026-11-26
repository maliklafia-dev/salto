package com.amundi.foa.pretrade.application.service;

import com.amundi.foa.pretrade.application.port.in.CheckPreTradeComplianceUseCase;
import com.amundi.foa.pretrade.application.port.in.OrderRequest;
import com.amundi.foa.pretrade.application.port.in.PrepareOrderDraftUseCase;
import com.amundi.foa.pretrade.application.port.in.SimulatePortfolioImpactUseCase;
import com.amundi.foa.pretrade.domain.audit.AuditAction;
import com.amundi.foa.pretrade.domain.compliance.ComplianceEngine;
import com.amundi.foa.pretrade.domain.compliance.ComplianceReport;
import com.amundi.foa.pretrade.domain.compliance.Mandate;
import com.amundi.foa.pretrade.domain.compliance.MandateOverrides;
import com.amundi.foa.pretrade.domain.model.ProposedOrder;
import com.amundi.foa.pretrade.domain.order.ComplianceNotApprovedException;
import com.amundi.foa.pretrade.domain.order.OrderDraft;
import com.amundi.foa.pretrade.domain.order.OrderDraftFactory;
import com.amundi.foa.pretrade.domain.simulation.SimulationEngine;
import com.amundi.foa.pretrade.domain.simulation.SimulationResult;
import java.util.List;
import java.util.Objects;

public class PreTradeService implements SimulatePortfolioImpactUseCase, CheckPreTradeComplianceUseCase, PrepareOrderDraftUseCase {

    private final PreTradeContextLoader contextLoader;
    private final OrderRequestTranslator translator;
    private final SimulationEngine simulation;
    private final ComplianceEngine compliance;
    private final OrderDraftFactory drafts;
    private final AuditTrail audit;

    public PreTradeService(PreTradeContextLoader contextLoader, OrderRequestTranslator translator,
                           SimulationEngine simulation, ComplianceEngine compliance, OrderDraftFactory drafts) {
        this(contextLoader, translator, simulation, compliance, drafts, AuditTrail.disabled());
    }

    public PreTradeService(PreTradeContextLoader contextLoader, OrderRequestTranslator translator,
                           SimulationEngine simulation, ComplianceEngine compliance, OrderDraftFactory drafts,
                           AuditTrail audit) {
        this.contextLoader = Objects.requireNonNull(contextLoader, "contextLoader");
        this.translator = Objects.requireNonNull(translator, "translator");
        this.simulation = Objects.requireNonNull(simulation, "simulation");
        this.compliance = Objects.requireNonNull(compliance, "compliance");
        this.drafts = Objects.requireNonNull(drafts, "drafts");
        this.audit = Objects.requireNonNull(audit, "audit");
    }

    @Override
    public SimulationResult simulate(String portfolioId, List<OrderRequest> orders) {
        PreTradeContext context = contextLoader.load(portfolioId);
        SimulationResult result = simulation.simulate(context.portfolio(), context.benchmark(), translator.translate(orders));
        audit.record(AuditAction.SIMULATION, portfolioId, "SIMULATED", false,
                "Simulated " + AuditTrail.count(orders) + " order(s)", AuditTrail.describe(orders));
        return result;
    }

    @Override
    public ComplianceReport check(String portfolioId, List<OrderRequest> orders, MandateOverrides overrides) {
        PreTradeContext context = contextLoader.load(portfolioId);
        Mandate mandate = context.mandate().withOverrides(overrides);
        ComplianceReport report = compliance.check(context.portfolio().apply(translator.translate(orders)), context.benchmark(), mandate);
        audit.record(AuditAction.COMPLIANCE_CHECK, portfolioId, report.status().name(), sandboxed(overrides),
                "Checked " + AuditTrail.count(orders) + " order(s) against " + report.mandate() + ": "
                        + report.violations().size() + " violation(s)",
                AuditTrail.describe(orders));
        return report;
    }

    /**
     * Re-runs the compliance check on the exact orders to draft, so a draft can never bypass the rules.
     */
    @Override
    public OrderDraft prepare(String portfolioId, List<OrderRequest> orders) {
        PreTradeContext context = contextLoader.load(portfolioId);
        List<ProposedOrder> proposed = translator.translate(orders);
        try {
            OrderDraft draft = drafts.create(context.portfolio().id(), proposed, checkShadow(context, proposed));
            audit.record(AuditAction.ORDER_DRAFT, portfolioId, "DRAFT", false,
                    "Prepared draft " + draft.draftId() + " for the dealing desk", AuditTrail.describe(orders));
            return draft;
        } catch (ComplianceNotApprovedException refused) {
            audit.record(AuditAction.ORDER_DRAFT_REFUSED, portfolioId, "REJECTED", false,
                    "Draft refused: " + refused.getMessage(), AuditTrail.describe(orders));
            throw refused;
        }
    }

    private static boolean sandboxed(MandateOverrides overrides) {
        return overrides != null && !overrides.isEmpty();
    }

    private ComplianceReport checkShadow(PreTradeContext context, List<ProposedOrder> proposed) {
        return compliance.check(context.portfolio().apply(proposed), context.benchmark(), context.mandate());
    }
}
