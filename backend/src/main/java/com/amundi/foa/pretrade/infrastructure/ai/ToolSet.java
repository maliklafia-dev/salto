package com.amundi.foa.pretrade.infrastructure.ai;

import com.amundi.foa.pretrade.application.copilot.AgentId;
import java.util.function.Function;

/**
 * An annotated tool class, the agent that owns its tools and how to create an instance bound to a widget collector.
 */
public record ToolSet(AgentId owner, Class<?> toolClass, Function<WidgetCollector, Object> factory) {

    public static ToolSet compliance(CopilotToolsFactory factory) {
        return new ToolSet(AgentId.COMPLIANCE, CopilotTools.class, factory::create);
    }
}
