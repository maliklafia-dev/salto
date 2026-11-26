package com.amundi.foa.pretrade.infrastructure.web;

import com.amundi.foa.pretrade.application.InvalidRequestException;
import com.amundi.foa.pretrade.application.port.in.OrderRequest;
import com.amundi.foa.pretrade.application.port.in.StressTestQuery;
import java.util.List;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/portfolios/{portfolioId}/stress-test")
public class StressTestController {

    private final StressTestQuery stressTest;

    public StressTestController(StressTestQuery stressTest) {
        this.stressTest = stressTest;
    }

    public record StressRequest(List<OrderRequest> orders, String scenario, Double scale) {
    }

    @PostMapping
    public StressTestQuery.Result stressTest(@PathVariable String portfolioId, @RequestBody StressRequest request) {
        if (request == null || request.scale() == null) {
            throw new InvalidRequestException("An explicit stress intensity is required");
        }
        return stressTest.stressTest(portfolioId, request.orders(), request.scenario(), request.scale());
    }
}
