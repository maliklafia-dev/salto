package com.amundi.foa.pretrade.application.copilot;

public record CapabilityCall(String capabilityId, String argumentsJson) {

    public CapabilityCall {
        argumentsJson = argumentsJson == null || argumentsJson.isBlank() ? "{}" : argumentsJson;
    }
}
