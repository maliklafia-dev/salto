package com.amundi.foa.pretrade.infrastructure.marketdata.providers;

import com.amundi.foa.pretrade.domain.market.MarketDataProvider;
import com.amundi.foa.pretrade.domain.market.ProviderException;
import com.amundi.foa.pretrade.domain.model.AssetType;
import com.amundi.foa.pretrade.domain.model.Instrument;
import com.amundi.foa.pretrade.infrastructure.marketdata.DemoDataset;
import com.amundi.foa.pretrade.infrastructure.marketdata.InMemoryMarketData;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.function.Function;

/**
 * Prints which live provider covers which instrument of the demo universe, for daily closes, news and fundamentals.
 * Run with: mvn -q exec:java -Dexec.mainClass=...MarketProviderProbe (FINNHUB_API_KEY optional).
 */
public final class MarketProviderProbe {

    private MarketProviderProbe() {
    }

    public static void main(String[] args) {
        Clock clock = Clock.systemUTC();
        HttpFetcher http = new JdkHttpFetcher(Duration.ofSeconds(3), Duration.ofSeconds(5));
        List<MarketDataProvider> providers = List.of(new YahooChartProvider(http, clock), new StooqProvider(http, clock),
                new FinnhubProvider(http, System.getenv("FINNHUB_API_KEY"), clock), new GdeltProvider(http, clock));
        List<Instrument> instruments = new InMemoryMarketData(new DemoDataset()).all().stream()
                .filter(instrument -> instrument.type() == AssetType.EQUITY).toList();
        System.out.printf("%-10s %-8s %-8s %-8s %-8s%n", "instrument", "yahoo", "stooq", "finnhub", "gdelt");
        for (Instrument instrument : instruments) {
            System.out.printf("%-10s %-8s %-8s %-8s %-8s%n", instrument.id().value(),
                    probe(providers.get(0), p -> p.dailyCloses(instrument, 30).isPresent()),
                    probe(providers.get(1), p -> p.dailyCloses(instrument, 30).isPresent()),
                    probe(providers.get(2), p -> p.fundamentals(instrument).isPresent() || !p.news(instrument, 7).isEmpty()),
                    probe(providers.get(3), p -> !p.news(instrument, 7).isEmpty()));
        }
    }

    private static String probe(MarketDataProvider provider, Function<MarketDataProvider, Boolean> call) {
        if (!provider.isConfigured()) {
            return "no-key";
        }
        try {
            return call.apply(provider) ? "yes" : "no";
        } catch (ProviderException failure) {
            return failure.reason().name().toLowerCase();
        } catch (RuntimeException fault) {
            return "error";
        }
    }
}
