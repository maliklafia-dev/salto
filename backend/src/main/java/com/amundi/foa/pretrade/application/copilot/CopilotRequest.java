package com.amundi.foa.pretrade.application.copilot;

import java.util.Optional;

public record CopilotRequest(String conversationId, String message, String portfolioId, CapabilityCall command,
                             String reverifyAnswerId) {

    public CopilotRequest(String conversationId, String message, String portfolioId, CapabilityCall command) {
        this(conversationId, message, portfolioId, command, null);
    }

    public static CopilotRequest reverify(String conversationId, String portfolioId, String answerId) {
        return new CopilotRequest(conversationId, "", portfolioId, null, answerId);
    }

    public static CopilotRequest freeText(String conversationId, String message, String portfolioId) {
        return new CopilotRequest(conversationId, message, portfolioId, null);
    }

    public Optional<CapabilityCall> directCommand() {
        return Optional.ofNullable(command);
    }
}
