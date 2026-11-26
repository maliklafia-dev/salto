package com.amundi.foa.pretrade.application.port.in;

import com.amundi.foa.pretrade.domain.capacity.CapacityResult;
import com.amundi.foa.pretrade.domain.compliance.MandateOverrides;
import java.util.List;

public interface FindMaxCompliantSizeUseCase {

    CapacityResult findMax(String portfolioId, List<OrderRequest> orders, MandateOverrides overrides);
}
