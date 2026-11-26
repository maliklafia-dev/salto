package com.amundi.foa.pretrade.application.port.in;

import com.amundi.foa.pretrade.domain.compliance.MandateCockpit;
import com.amundi.foa.pretrade.domain.compliance.MandateOverrides;

public interface MandateCockpitQuery {

    MandateCockpit cockpit(String portfolioId, MandateOverrides overrides);
}
