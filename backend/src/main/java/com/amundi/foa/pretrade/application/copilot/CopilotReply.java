package com.amundi.foa.pretrade.application.copilot;

import java.util.List;

public record CopilotReply(String conversationId, String reply, List<CopilotWidget> widgets, ExecutionTrace trace,
                           String answerId, Verification verification) {

    public CopilotReply {
        widgets = List.copyOf(widgets);
        verification = verification == null ? Verification.notApplicable() : verification;
    }

    public CopilotReply(String conversationId, String reply, List<CopilotWidget> widgets, ExecutionTrace trace) {
        this(conversationId, reply, widgets, trace, null, Verification.notApplicable());
    }
}
