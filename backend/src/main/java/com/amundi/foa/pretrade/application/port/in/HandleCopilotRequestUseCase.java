package com.amundi.foa.pretrade.application.port.in;

import com.amundi.foa.pretrade.application.copilot.CopilotReply;
import com.amundi.foa.pretrade.application.copilot.CopilotRequest;

public interface HandleCopilotRequestUseCase {

    CopilotReply handle(CopilotRequest request);

    boolean isLanguageModelAvailable();
}
