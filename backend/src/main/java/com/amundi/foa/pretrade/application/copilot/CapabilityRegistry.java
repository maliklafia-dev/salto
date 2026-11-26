package com.amundi.foa.pretrade.application.copilot;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class CapabilityRegistry {

    private final Map<String, CapabilityDescriptor> byId = new LinkedHashMap<>();

    public CapabilityRegistry(List<CapabilityDescriptor> capabilities) {
        for (CapabilityDescriptor capability : capabilities) {
            if (byId.putIfAbsent(capability.id(), capability) != null) {
                throw new IllegalArgumentException("Capability registered twice: " + capability.id());
            }
        }
    }

    public Optional<CapabilityDescriptor> find(String capabilityId) {
        return Optional.ofNullable(byId.get(capabilityId));
    }

    public List<CapabilityDescriptor> ownedBy(AgentId agent) {
        return byId.values().stream().filter(capability -> capability.owner().equals(agent)).toList();
    }

    public List<String> ids() {
        return List.copyOf(byId.keySet());
    }
}
