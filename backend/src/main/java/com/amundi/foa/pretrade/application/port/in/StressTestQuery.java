package com.amundi.foa.pretrade.application.port.in;

import java.math.BigDecimal;
import java.util.List;

public interface StressTestQuery {

    Result stressTest(String portfolioId, List<OrderRequest> orders, String scenario, double scale);

    record Result(String portfolioId, String scenario, double scale,
                  double beforeReturnFraction, double afterReturnFraction,
                  BigDecimal beforePnlEur, BigDecimal afterPnlEur) {
    }
}
