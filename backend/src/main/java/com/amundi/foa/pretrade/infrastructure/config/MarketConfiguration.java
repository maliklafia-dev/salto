package com.amundi.foa.pretrade.infrastructure.config;

import com.amundi.foa.pretrade.application.market.MarketDataService;
import com.amundi.foa.pretrade.application.market.QuoteBoardRefresher;
import com.amundi.foa.pretrade.application.market.StalenessPolicy;
import com.amundi.foa.pretrade.application.market.TokenBucket;
import com.amundi.foa.pretrade.application.service.InstrumentResolver;
import com.amundi.foa.pretrade.application.service.MarketInsightService;
import com.amundi.foa.pretrade.application.service.OrderRequestTranslator;
import com.amundi.foa.pretrade.application.service.PreTradeContextLoader;
import com.amundi.foa.pretrade.application.service.RiskLensService;
import com.amundi.foa.pretrade.domain.lookthrough.LookThroughEngine;
import com.amundi.foa.pretrade.domain.market.DataKind;
import com.amundi.foa.pretrade.domain.market.MarketDataProvider;
import com.amundi.foa.pretrade.domain.port.InstrumentCatalog;
import com.amundi.foa.pretrade.domain.port.PortfolioRepository;
import com.amundi.foa.pretrade.infrastructure.marketdata.providers.DemoMarketDataProvider;
import com.amundi.foa.pretrade.infrastructure.marketdata.providers.FinnhubProvider;
import com.amundi.foa.pretrade.infrastructure.marketdata.providers.GdeltProvider;
import com.amundi.foa.pretrade.infrastructure.marketdata.providers.HttpFetcher;
import com.amundi.foa.pretrade.infrastructure.marketdata.providers.JdkHttpFetcher;
import com.amundi.foa.pretrade.infrastructure.marketdata.providers.StooqProvider;
import com.amundi.foa.pretrade.infrastructure.marketdata.providers.YahooChartProvider;
import com.amundi.foa.pretrade.infrastructure.web.MarketStreamHub;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Configuration(proxyBeanMethods = false)
public class MarketConfiguration {

    private static final long STREAM_TIMEOUT_MILLIS = Duration.ofMinutes(30).toMillis();

    @Bean
    Clock marketClock() {
        return Clock.systemUTC();
    }

    @Bean
    MarketDataService marketDataService(InstrumentCatalog catalog, Clock clock,
                                        @Value("${market.live-enabled:true}") boolean liveEnabled,
                                        @Value("${market.finnhub.api-key:}") String finnhubKey,
                                        @Value("${market.finnhub.calls-per-minute:50}") int finnhubRate,
                                        @Value("${market.keyless.calls-per-minute:30}") int keylessRate,
                                        @Value("${market.gdelt.calls-per-minute:10}") int gdeltRate) {
        HttpFetcher http = new JdkHttpFetcher(Duration.ofSeconds(3), Duration.ofSeconds(5));
        DemoMarketDataProvider demo = new DemoMarketDataProvider(clock);
        YahooChartProvider yahoo = new YahooChartProvider(http, clock);
        StooqProvider stooq = new StooqProvider(http, clock);
        FinnhubProvider finnhub = new FinnhubProvider(http, finnhubKey, clock);
        GdeltProvider gdelt = new GdeltProvider(http, clock);
        Map<DataKind, List<MarketDataProvider>> chains = new EnumMap<>(DataKind.class);
        chains.put(DataKind.QUOTE, chain(liveEnabled, demo, yahoo, stooq));
        chains.put(DataKind.DAILY_CLOSES, chain(liveEnabled, demo, yahoo, stooq));
        chains.put(DataKind.NEWS, chain(liveEnabled, demo, finnhub, gdelt));
        chains.put(DataKind.FUNDAMENTALS, chain(liveEnabled, demo, finnhub));
        Map<String, TokenBucket> limits = Map.of(
                "finnhub", new TokenBucket(finnhubRate, clock),
                "yahoo", new TokenBucket(keylessRate, clock),
                "stooq", new TokenBucket(keylessRate, clock),
                "gdelt", new TokenBucket(gdeltRate, clock));
        Map<DataKind, Duration> ttl = new EnumMap<>(DataKind.class);
        ttl.put(DataKind.QUOTE, Duration.ofSeconds(25));
        ttl.put(DataKind.DAILY_CLOSES, Duration.ofMinutes(30));
        ttl.put(DataKind.NEWS, Duration.ofMinutes(15));
        ttl.put(DataKind.FUNDAMENTALS, Duration.ofHours(12));
        return new MarketDataService(catalog, chains, limits, ttl, StalenessPolicy.defaults(), clock);
    }

    @Bean
    RiskLensService riskLensService(PreTradeContextLoader loader, InstrumentCatalog catalog, LookThroughEngine lookThrough,
                                    MarketDataService market) {
        return new RiskLensService(loader, new OrderRequestTranslator(new InstrumentResolver(catalog)), lookThrough, catalog, market);
    }

    @Bean
    MarketInsightService marketInsightService(PortfolioRepository portfolios, InstrumentCatalog catalog, MarketDataService market) {
        return new MarketInsightService(portfolios, catalog, market);
    }

    @Bean
    MarketStreamHub marketStreamHub() {
        return new MarketStreamHub(() -> new SseEmitter(STREAM_TIMEOUT_MILLIS), MarketStreamHub.MAX_SUBSCRIBERS);
    }

    @Bean
    QuoteBoardRefresher quoteBoardRefresher(PortfolioRepository portfolios, InstrumentCatalog catalog, MarketDataService market,
                                            MarketStreamHub hub, Clock clock) {
        return new QuoteBoardRefresher(portfolios, catalog, market, hub, clock);
    }

    @Bean
    QuoteStreamScheduler quoteStreamScheduler(QuoteBoardRefresher refresher, MarketStreamHub hub) {
        return new QuoteStreamScheduler(refresher, hub);
    }

    private static List<MarketDataProvider> chain(boolean liveEnabled, MarketDataProvider demo, MarketDataProvider... live) {
        List<MarketDataProvider> chain = new ArrayList<>();
        if (liveEnabled) {
            chain.addAll(List.of(live));
        }
        chain.add(demo);
        return chain;
    }

    /**
     * Refreshes the quote board of every fund that has a stream subscriber.
     */
    public static class QuoteStreamScheduler {

        private static final System.Logger LOG = System.getLogger(QuoteStreamScheduler.class.getName());
        private final QuoteBoardRefresher refresher;
        private final MarketStreamHub hub;

        QuoteStreamScheduler(QuoteBoardRefresher refresher, MarketStreamHub hub) {
            this.refresher = refresher;
            this.hub = hub;
        }

        @Scheduled(fixedDelayString = "${market.stream.refresh-millis:30000}", initialDelay = 5000)
        public void refresh() {
            for (String portfolioId : hub.watchedPortfolios()) {
                try {
                    refresher.refresh(portfolioId);
                } catch (RuntimeException failure) {
                    LOG.log(System.Logger.Level.WARNING, "Quote refresh failed for {0}: {1}", portfolioId,
                            failure.getClass().getSimpleName());
                }
            }
        }
    }
}
