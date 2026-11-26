package com.amundi.foa.pretrade.application.copilot;

public record CapabilityDescriptor(String id, AgentId owner, String description) {

    public CapabilityDescriptor {
        if (id == null || id.isBlank() || owner == null) {
            throw new IllegalArgumentException("Capability id and owner are required");
        }
        description = description == null ? "" : description;
    }
}
