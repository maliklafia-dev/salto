package com.amundi.foa.pretrade.infrastructure.ai;

import com.amundi.foa.pretrade.application.copilot.CopilotReply;
import com.amundi.foa.pretrade.application.copilot.CopilotWidget;
import com.amundi.foa.pretrade.application.copilot.ExecutionTrace;
import com.amundi.foa.pretrade.application.copilot.Verification;
import java.util.List;

public record ChatAnswer(String conversationId, String reply, List<CopilotWidget> widgets, ExecutionTrace trace, String answerId,
                         Verification verification) {

    public ChatAnswer(String conversationId, String reply, List<CopilotWidget> widgets, ExecutionTrace trace) {
        this(conversationId, reply, widgets, trace, null, Verification.notApplicable());
    }

    public static ChatAnswer of(CopilotReply reply) {
        return new ChatAnswer(reply.conversationId(), reply.reply(), reply.widgets(), reply.trace(), reply.answerId(),
                reply.verification());
    }
}
