package com.amundi.foa.pretrade.application.port.in;

import com.amundi.foa.pretrade.domain.lookthrough.ExposureReport;

public interface LookThroughExposureQuery {

    ExposureReport exposure(String portfolioId, String exposureType, String exposureValue);

    ExposureBreakdown breakdown(String portfolioId, String exposureType);
}
