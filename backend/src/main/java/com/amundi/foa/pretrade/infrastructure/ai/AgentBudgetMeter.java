package com.amundi.foa.pretrade.infrastructure.ai;

import java.util.ArrayList;
import java.util.List;

/**
 * Counts the tool and model calls of one agent request. Shared by the tool callbacks of that request only.
 */
public final class AgentBudgetMeter {

    private final int maxToolCalls;
    private final int maxModelCalls;
    private final List<String> capabilitiesCalled = new ArrayList<>();
    private int modelCalls;

    public AgentBudgetMeter(int maxToolCalls, int maxModelCalls) {
        this.maxToolCalls = maxToolCalls;
        this.maxModelCalls = maxModelCalls;
    }

    public synchronized void beforeToolCall(String capabilityId) {
        if (capabilitiesCalled.size() >= maxToolCalls) {
            throw new BudgetExhaustedException("tool calls");
        }
        capabilitiesCalled.add(capabilityId);
    }

    public synchronized void beforeModelCall() {
        if (modelCalls >= maxModelCalls) {
            throw new BudgetExhaustedException("model calls");
        }
        modelCalls++;
    }

    public synchronized List<String> capabilitiesCalled() {
        return List.copyOf(capabilitiesCalled);
    }

    public synchronized int modelCalls() {
        return modelCalls;
    }
}
