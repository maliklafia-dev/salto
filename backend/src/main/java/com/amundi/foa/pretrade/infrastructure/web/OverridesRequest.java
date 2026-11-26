package com.amundi.foa.pretrade.infrastructure.web;

import java.math.BigDecimal;
import java.util.Map;

public record OverridesRequest(Map<String, BigDecimal> overrides) {
}
