package com.amundi.foa.pretrade.application.copilot;

import java.util.List;

public record AgentSpec(AgentId id, List<CapabilityDescriptor> capabilities) {

    public AgentSpec {
        capabilities = List.copyOf(capabilities);
    }

    public List<String> capabilityIds() {
        return capabilities.stream().map(CapabilityDescriptor::id).toList();
    }
}
