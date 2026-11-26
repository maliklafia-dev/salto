package com.amundi.foa.pretrade.infrastructure.web;

import com.amundi.foa.pretrade.application.port.in.ScenarioRequest;
import com.amundi.foa.pretrade.domain.compliance.MandateOverrides;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record ScenariosRequest(List<ScenarioRequest> scenarios, Map<String, BigDecimal> overrides) {

    public MandateOverrides mandateOverrides() {
        return MandateOverrides.of(overrides);
    }
}
