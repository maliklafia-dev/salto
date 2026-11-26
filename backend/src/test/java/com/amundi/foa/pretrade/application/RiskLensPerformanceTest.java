package com.amundi.foa.pretrade.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.application.market.MarketDataService;
import com.amundi.foa.pretrade.application.market.StalenessPolicy;
import com.amundi.foa.pretrade.application.port.in.OrderRequest;
import com.amundi.foa.pretrade.application.service.InstrumentResolver;
import com.amundi.foa.pretrade.application.service.OrderRequestTranslator;
import com.amundi.foa.pretrade.application.service.RiskLensService;
import com.amundi.foa.pretrade.domain.market.DataKind;
import com.amundi.foa.pretrade.domain.market.MarketDataProvider;
import com.amundi.foa.pretrade.infrastructure.DemoWiring;
import com.amundi.foa.pretrade.infrastructure.marketdata.providers.DemoMarketDataProvider;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RiskLensPerformanceTest {

    @Test
    void a_before_and_after_risk_lens_takes_less_than_500_ms_once_prices_are_cached() {
        DemoWiring wiring = new DemoWiring();
        Map<DataKind, List<MarketDataProvider>> chains = new EnumMap<>(DataKind.class);
        Map<DataKind, Duration> ttl = new EnumMap<>(DataKind.class);
        for (DataKind kind : DataKind.values()) {
            chains.put(kind, List.of(new DemoMarketDataProvider(Clock.systemUTC())));
            ttl.put(kind, Duration.ofMinutes(10));
        }
        RiskLensService service = new RiskLensService(wiring.loader, new OrderRequestTranslator(new InstrumentResolver(wiring.marketData)),
                wiring.lookThrough, wiring.marketData,
                new MarketDataService(wiring.marketData, chains, Map.of(), ttl, StalenessPolicy.defaults(), Clock.systemUTC()));
        List<OrderRequest> swap = List.of(new OrderRequest("SELL", "TotalEnergies", new BigDecimal("5000000"), null),
                new OrderRequest("BUY", "ASML", new BigDecimal("5000000"), null));
        service.riskLens("AMUNDI-EUR-ISR", swap);

        long worst = 0;
        for (int run = 0; run < 5; run++) {
            long start = System.nanoTime();
            service.riskLens("AMUNDI-EUR-ISR", swap);
            worst = Math.max(worst, System.nanoTime() - start);
        }

        assertThat(worst / 1_000_000L).isLessThan(500L);
    }
}
