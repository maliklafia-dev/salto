package com.amundi.foa.pretrade.application.copilot;

import java.util.List;

public interface CapabilityExecutor {

    List<CopilotWidget> execute(CapabilityCall call, String portfolioId);
}
