package com.amundi.foa.pretrade.application.service;

import com.amundi.foa.pretrade.application.InvalidRequestException;
import com.amundi.foa.pretrade.application.port.in.CompareScenariosUseCase;
import com.amundi.foa.pretrade.application.port.in.ScenarioComparison;
import com.amundi.foa.pretrade.application.port.in.ScenarioRequest;
import com.amundi.foa.pretrade.domain.compliance.Mandate;
import com.amundi.foa.pretrade.domain.compliance.MandateOverrides;
import com.amundi.foa.pretrade.domain.model.DomainException;
import com.amundi.foa.pretrade.domain.model.ProposedOrder;
import com.amundi.foa.pretrade.domain.scenario.ScenarioAnalyzer;
import com.amundi.foa.pretrade.domain.scenario.ScenarioOutcome;
import com.amundi.foa.pretrade.domain.audit.AuditAction;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class ScenarioComparisonService implements CompareScenariosUseCase {

    static final int MAX_SCENARIOS = 4;
    static final int MAX_NAME_LENGTH = 40;

    private final PreTradeContextLoader contextLoader;
    private final OrderRequestTranslator translator;
    private final ScenarioAnalyzer analyzer;
    private final AuditTrail audit;

    public ScenarioComparisonService(PreTradeContextLoader contextLoader, OrderRequestTranslator translator,
                                     ScenarioAnalyzer analyzer) {
        this(contextLoader, translator, analyzer, AuditTrail.disabled());
    }

    public ScenarioComparisonService(PreTradeContextLoader contextLoader, OrderRequestTranslator translator,
                                     ScenarioAnalyzer analyzer, AuditTrail audit) {
        this.contextLoader = Objects.requireNonNull(contextLoader, "contextLoader");
        this.translator = Objects.requireNonNull(translator, "translator");
        this.analyzer = Objects.requireNonNull(analyzer, "analyzer");
        this.audit = Objects.requireNonNull(audit, "audit");
    }

    @Override
    public ScenarioComparison compare(String portfolioId, List<ScenarioRequest> scenarios, MandateOverrides overrides) {
        if (scenarios == null || scenarios.isEmpty() || scenarios.size() > MAX_SCENARIOS) {
            throw new InvalidRequestException("Between 1 and " + MAX_SCENARIOS + " scenarios are required");
        }
        PreTradeContext context = contextLoader.load(portfolioId);
        Mandate mandate = context.mandate().withOverrides(overrides);
        List<ScenarioOutcome> outcomes = new ArrayList<>();
        for (int index = 0; index < scenarios.size(); index++) {
            outcomes.add(analyze(context, mandate, scenarios.get(index), index + 1));
        }
        ScenarioComparison comparison = new ScenarioComparison(mandate.name(),
                analyzer.baseline(context.portfolio(), context.benchmark(), mandate), outcomes);
        long approved = outcomes.stream().filter(outcome -> !outcome.isFailure() && outcome.report().isApproved()).count();
        audit.record(AuditAction.SCENARIO_COMPARISON, portfolioId, approved + "/" + outcomes.size() + " APPROVED",
                overrides != null && !overrides.isEmpty(), "Compared " + outcomes.size() + " scenario(s) under " + mandate.name(),
                outcomes.stream().map(ScenarioOutcome::name).collect(java.util.stream.Collectors.joining("; ")));
        return comparison;
    }

    private ScenarioOutcome analyze(PreTradeContext context, Mandate mandate, ScenarioRequest scenario, int position) {
        String name = nameOf(scenario, position);
        List<ProposedOrder> orders;
        try {
            orders = translator.translate(scenario == null ? null : scenario.orders());
        } catch (InvalidRequestException | DomainException invalid) {
            return ScenarioOutcome.failed(name, List.of(), invalid.getMessage());
        }
        return analyzer.analyze(name, context.portfolio(), context.benchmark(), mandate, orders);
    }

    private static String nameOf(ScenarioRequest scenario, int position) {
        String name = scenario == null || scenario.name() == null ? "" : scenario.name().strip();
        if (name.isEmpty()) {
            return "Scenario " + position;
        }
        return name.length() > MAX_NAME_LENGTH ? name.substring(0, MAX_NAME_LENGTH) : name;
    }
}
