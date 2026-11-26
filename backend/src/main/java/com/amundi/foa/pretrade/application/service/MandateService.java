package com.amundi.foa.pretrade.application.service;

import com.amundi.foa.pretrade.application.port.in.MandateCockpitQuery;
import com.amundi.foa.pretrade.application.port.in.MandateDescription;
import com.amundi.foa.pretrade.application.port.in.MandateQuery;
import com.amundi.foa.pretrade.domain.compliance.ComplianceEngine;
import com.amundi.foa.pretrade.domain.compliance.Mandate;
import com.amundi.foa.pretrade.domain.compliance.MandateCockpit;
import com.amundi.foa.pretrade.domain.compliance.MandateOverrides;
import java.util.List;
import java.util.Objects;

public class MandateService implements MandateQuery, MandateCockpitQuery {

    private final PreTradeContextLoader contextLoader;
    private final ComplianceEngine compliance;

    public MandateService(PreTradeContextLoader contextLoader, ComplianceEngine compliance) {
        this.contextLoader = Objects.requireNonNull(contextLoader, "contextLoader");
        this.compliance = Objects.requireNonNull(compliance, "compliance");
    }

    @Override
    public MandateDescription describe(String portfolioId) {
        Mandate mandate = contextLoader.load(portfolioId).mandate();
        List<MandateDescription.Rule> rules = mandate.rules().stream()
                .map(rule -> new MandateDescription.Rule(rule.code(), rule.description(), rule.parameters()))
                .toList();
        return new MandateDescription(mandate.name(), rules);
    }

    @Override
    public MandateCockpit cockpit(String portfolioId, MandateOverrides overrides) {
        PreTradeContext context = contextLoader.load(portfolioId);
        return compliance.cockpit(context.portfolio(), context.benchmark(), context.mandate().withOverrides(overrides));
    }
}
