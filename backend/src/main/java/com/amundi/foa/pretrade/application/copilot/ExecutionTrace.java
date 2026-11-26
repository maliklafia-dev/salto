package com.amundi.foa.pretrade.application.copilot;

import java.util.List;

public record ExecutionTrace(Route route, String agentId, List<String> capabilitiesCalled, int modelCalls,
                             TokenUsage tokens, long durationMillis, RequestOutcome outcome) {

    public ExecutionTrace {
        capabilitiesCalled = List.copyOf(capabilitiesCalled);
        tokens = tokens == null ? TokenUsage.NONE : tokens;
    }
}
