package com.amundi.foa.pretrade.application.port.in;

import java.util.List;

public interface RiskLensQuery {

    RiskLensReport riskLens(String portfolioId, List<OrderRequest> orders);
}
