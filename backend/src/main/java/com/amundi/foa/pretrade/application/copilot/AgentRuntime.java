package com.amundi.foa.pretrade.application.copilot;

public interface AgentRuntime {

    boolean isAvailable();

    AgentRun run(AgentSpec agent, AgentTask task, Budget budget);
}
