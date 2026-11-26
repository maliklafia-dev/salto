package com.amundi.foa.pretrade.infrastructure.ai;

import com.amundi.foa.pretrade.application.copilot.CapabilityDescriptor;
import com.amundi.foa.pretrade.application.copilot.CapabilityRegistry;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;
import org.springframework.ai.tool.method.MethodToolCallback;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.ai.tool.support.ToolDefinitions;

/**
 * Builds the capability registry and the tool callbacks of every agent from the annotated tool classes, so the
 * chat agents, the direct commands and the MCP server share one contract. Tool definitions and their JSON schemas
 * are computed once; each request only binds them to its own tool instances and widget collector.
 */
public class CopilotCapabilities {

    private final List<ToolSet> toolSets;
    private final List<ToolMethod> toolMethods;
    private final CapabilityRegistry registry;

    public CopilotCapabilities(CopilotToolsFactory complianceTools) {
        this(List.of(ToolSet.compliance(complianceTools)));
    }

    public CopilotCapabilities(List<ToolSet> toolSets) {
        this.toolSets = List.copyOf(toolSets);
        this.toolMethods = this.toolSets.stream()
                .flatMap(toolSet -> Arrays.stream(toolSet.toolClass().getMethods())
                        .filter(method -> method.isAnnotationPresent(Tool.class))
                        .sorted(Comparator.comparing(Method::getName))
                        .map(method -> new ToolMethod(toolSet, method, ToolDefinitions.from(method), ToolMetadata.from(method))))
                .toList();
        this.registry = new CapabilityRegistry(toolMethods.stream()
                .map(tool -> new CapabilityDescriptor(tool.definition().name(), tool.toolSet().owner(), tool.definition().description()))
                .toList());
    }

    public CapabilityRegistry registry() {
        return registry;
    }

    public ToolCallbackProvider mcpProvider() {
        Object[] instances = toolSets.stream().map(toolSet -> toolSet.factory().apply(WidgetCollector.discarding())).toArray();
        return MethodToolCallbackProvider.builder().toolObjects(instances).build();
    }

    public List<ToolCallback> toolCallbacks(WidgetCollector widgets, Collection<String> capabilityIds) {
        Map<ToolSet, Object> instances = new HashMap<>();
        return toolMethods.stream()
                .filter(tool -> capabilityIds.contains(tool.definition().name()))
                .<ToolCallback>map(tool -> MethodToolCallback.builder()
                        .toolDefinition(tool.definition())
                        .toolMetadata(tool.metadata())
                        .toolMethod(tool.method())
                        .toolObject(instances.computeIfAbsent(tool.toolSet(), toolSet -> toolSet.factory().apply(widgets)))
                        .build())
                .toList();
    }

    public Optional<ToolCallback> toolCallback(WidgetCollector widgets, String capabilityId) {
        return toolCallbacks(widgets, List.of(capabilityId)).stream().findFirst();
    }

    private record ToolMethod(ToolSet toolSet, Method method, ToolDefinition definition, ToolMetadata metadata) {
    }
}
