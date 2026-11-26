package com.amundi.foa.pretrade.application.port.in;

import com.amundi.foa.pretrade.domain.scenario.ScenarioOutcome;
import java.util.List;

public record ScenarioComparison(String mandate, ScenarioOutcome baseline, List<ScenarioOutcome> scenarios) {

    public ScenarioComparison {
        scenarios = List.copyOf(scenarios);
    }
}
