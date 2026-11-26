package com.amundi.foa.pretrade.application.port.in;

import com.amundi.foa.pretrade.domain.lookthrough.ExposureType;
import com.amundi.foa.pretrade.domain.model.Weight;
import java.util.Map;

public record ExposureBreakdown(ExposureType type, Map<String, Weight> weights) {
}
