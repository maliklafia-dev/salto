package com.amundi.foa.pretrade.application.copilot;

public record RouteDecision(AgentId agent, boolean modelUsed, TokenUsage tokens) {
}
