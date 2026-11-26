package com.amundi.foa.pretrade.application.port.in;

import com.amundi.foa.pretrade.domain.compliance.MandateOverrides;
import java.util.List;

public interface CompareScenariosUseCase {

    ScenarioComparison compare(String portfolioId, List<ScenarioRequest> scenarios, MandateOverrides overrides);
}
