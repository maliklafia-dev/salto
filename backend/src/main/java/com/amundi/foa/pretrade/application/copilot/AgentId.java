package com.amundi.foa.pretrade.application.copilot;

public record AgentId(String value) {

    public static final AgentId COMPLIANCE = new AgentId("compliance");
    public static final AgentId QUANT_RISK = new AgentId("quant-risk");
    public static final AgentId MARKET_CONTEXT = new AgentId("market-context");
    public static final AgentId FUNDAMENTAL = new AgentId("fundamental");
    public static final AgentId TECHNICAL = new AgentId("technical");

    public AgentId {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Agent id must not be blank");
        }
    }
}
