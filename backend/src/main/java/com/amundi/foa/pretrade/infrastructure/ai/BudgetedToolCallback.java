package com.amundi.foa.pretrade.infrastructure.ai;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;

public final class BudgetedToolCallback implements ToolCallback {

    private final ToolCallback delegate;
    private final AgentBudgetMeter meter;

    public BudgetedToolCallback(ToolCallback delegate, AgentBudgetMeter meter) {
        this.delegate = delegate;
        this.meter = meter;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return delegate.getToolDefinition();
    }

    @Override
    public ToolMetadata getToolMetadata() {
        return delegate.getToolMetadata();
    }

    @Override
    public String call(String toolInput) {
        meter.beforeToolCall(delegate.getToolDefinition().name());
        return delegate.call(toolInput);
    }

    @Override
    public String call(String toolInput, ToolContext toolContext) {
        meter.beforeToolCall(delegate.getToolDefinition().name());
        return delegate.call(toolInput, toolContext);
    }
}
