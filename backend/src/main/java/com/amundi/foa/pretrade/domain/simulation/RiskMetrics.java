package com.amundi.foa.pretrade.domain.simulation;

import java.math.BigDecimal;

/**
 * Ex-ante tracking error and active share, both expressed in percent.
 */
public record RiskMetrics(BigDecimal trackingErrorPercent, BigDecimal activeSharePercent) {
}
