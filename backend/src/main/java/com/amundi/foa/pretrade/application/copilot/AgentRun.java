package com.amundi.foa.pretrade.application.copilot;

import java.util.List;

public record AgentRun(String reply, List<CopilotWidget> widgets, List<String> capabilitiesCalled, int modelCalls,
                       TokenUsage tokens, RequestOutcome outcome) {

    public AgentRun {
        widgets = List.copyOf(widgets);
        capabilitiesCalled = List.copyOf(capabilitiesCalled);
        tokens = tokens == null ? TokenUsage.NONE : tokens;
    }
}
