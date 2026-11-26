package com.amundi.foa.pretrade.application.port.in;

import com.amundi.foa.pretrade.domain.model.Money;

public record PortfolioSummary(String id, String name, String benchmark, String mandate, Money totalAssets) {
}
