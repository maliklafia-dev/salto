package com.amundi.foa.pretrade.infrastructure.web;

import com.amundi.foa.pretrade.application.port.in.RiskLensQuery;
import com.amundi.foa.pretrade.application.port.in.RiskLensReport;
import java.util.List;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/portfolios/{portfolioId}")
public class RiskLensController {

    private final RiskLensQuery riskLens;

    public RiskLensController(RiskLensQuery riskLens) {
        this.riskLens = riskLens;
    }

    @PostMapping("/risk-lens")
    public RiskLensReport riskLens(@PathVariable String portfolioId, @RequestBody(required = false) OrdersRequest request) {
        return riskLens.riskLens(portfolioId, request == null || request.orders() == null ? List.of() : request.orders());
    }
}
