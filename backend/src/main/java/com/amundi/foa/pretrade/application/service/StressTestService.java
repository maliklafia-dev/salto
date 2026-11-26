package com.amundi.foa.pretrade.application.service;

import com.amundi.foa.pretrade.application.InvalidRequestException;
import com.amundi.foa.pretrade.application.port.in.OrderRequest;
import com.amundi.foa.pretrade.application.port.in.StressTestQuery;
import com.amundi.foa.pretrade.domain.lookthrough.ExposureType;
import com.amundi.foa.pretrade.domain.lookthrough.LookThroughEngine;
import com.amundi.foa.pretrade.domain.model.Portfolio;
import com.amundi.foa.pretrade.domain.model.Sector;
import com.amundi.foa.pretrade.domain.risk.StressScenario;
import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class StressTestService implements StressTestQuery {

    private final PreTradeContextLoader contextLoader;
    private final OrderRequestTranslator translator;
    private final LookThroughEngine lookThrough;

    public StressTestService(PreTradeContextLoader contextLoader, OrderRequestTranslator translator,
                             LookThroughEngine lookThrough) {
        this.contextLoader = Objects.requireNonNull(contextLoader, "contextLoader");
        this.translator = Objects.requireNonNull(translator, "translator");
        this.lookThrough = Objects.requireNonNull(lookThrough, "lookThrough");
    }

    @Override
    public Result stressTest(String portfolioId, List<OrderRequest> orders, String scenario, double scale) {
        if (!Double.isFinite(scale) || scale < 0 || scale > 2) {
            throw new InvalidRequestException("Stress intensity must be a finite number between 0 and 2");
        }
        StressScenario stress = scenario(scenario);
        Portfolio before = contextLoader.load(portfolioId).portfolio();
        Portfolio after = orders == null || orders.isEmpty() ? before : before.apply(translator.translate(orders));
        double beforeReturn = stress.loss(sectorWeights(before)) * scale;
        double afterReturn = after == before ? beforeReturn : stress.loss(sectorWeights(after)) * scale;
        return new Result(portfolioId, stress.name(), scale, roundedFraction(beforeReturn), roundedFraction(afterReturn),
                before.totalValue().times(BigDecimal.valueOf(beforeReturn)).amount(),
                after.totalValue().times(BigDecimal.valueOf(afterReturn)).amount());
    }

    private Map<Sector, Double> sectorWeights(Portfolio portfolio) {
        Map<Sector, Double> weights = new EnumMap<>(Sector.class);
        lookThrough.breakdown(portfolio, ExposureType.SECTOR)
                .forEach((sector, weight) -> weights.put(Sector.valueOf(sector), weight.fraction().doubleValue()));
        return weights;
    }

    private static StressScenario scenario(String value) {
        if (value == null) throw new InvalidRequestException("A known stress scenario is required");
        try {
            return StressScenario.valueOf(value);
        } catch (IllegalArgumentException invalid) {
            throw new InvalidRequestException("A known stress scenario is required");
        }
    }

    private static double roundedFraction(double value) {
        return Math.round(value * 1_000_000d) / 1_000_000d;
    }
}
