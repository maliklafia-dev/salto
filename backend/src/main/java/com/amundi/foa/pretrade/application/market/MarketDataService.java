package com.amundi.foa.pretrade.application.market;

import com.amundi.foa.pretrade.application.InvalidRequestException;
import com.amundi.foa.pretrade.application.port.in.MarketDataQuery;
import com.amundi.foa.pretrade.domain.market.DataKind;
import com.amundi.foa.pretrade.domain.market.Fundamentals;
import com.amundi.foa.pretrade.domain.market.MarketDataProvider;
import com.amundi.foa.pretrade.domain.market.NewsItem;
import com.amundi.foa.pretrade.domain.market.PriceHistory;
import com.amundi.foa.pretrade.domain.market.Provenance;
import com.amundi.foa.pretrade.domain.market.ProviderException;
import com.amundi.foa.pretrade.domain.market.Quote;
import com.amundi.foa.pretrade.domain.market.Sourced;
import com.amundi.foa.pretrade.domain.model.Instrument;
import com.amundi.foa.pretrade.domain.model.InstrumentId;
import com.amundi.foa.pretrade.domain.port.InstrumentCatalog;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Asks the providers of each kind of data in order, skipping those that are not configured, rate limited, failing or
 * without data, and always ends with the provider configured last (the demo dataset). A provider that failed is left
 * aside for a minute. Results are cached per kind in a bounded cache; demo fallbacks are kept one minute at most so
 * live data comes back quickly.
 */
public final class MarketDataService implements MarketDataQuery {

    public static final int MAX_DAYS = 1300;
    public static final int MAX_NEWS_DAYS = 30;
    static final int MAX_CACHE_ENTRIES = 2000;
    static final Duration OUTAGE_COOLDOWN = Duration.ofSeconds(60);
    static final Duration DEMO_FALLBACK_TTL = Duration.ofSeconds(60);
    private static final System.Logger LOG = System.getLogger(MarketDataService.class.getName());

    private final InstrumentCatalog catalog;
    private final Map<DataKind, List<MarketDataProvider>> chains;
    private final Map<String, TokenBucket> rateLimits;
    private final Map<DataKind, Duration> cacheTtl;
    private final StalenessPolicy staleness;
    private final Clock clock;
    private final Map<String, Cached> cache = Collections.synchronizedMap(new LinkedHashMap<>(256, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Cached> eldest) {
            return size() > MAX_CACHE_ENTRIES;
        }
    });
    private final Map<String, Instant> cooldowns = new ConcurrentHashMap<>();
    private final Map<String, ProviderStatus> statuses = new ConcurrentHashMap<>();
    private final Map<String, MarketDataProvider> providers = new LinkedHashMap<>();

    public MarketDataService(InstrumentCatalog catalog, Map<DataKind, List<MarketDataProvider>> chains,
                             Map<String, TokenBucket> rateLimits, Map<DataKind, Duration> cacheTtl,
                             StalenessPolicy staleness, Clock clock) {
        this.catalog = catalog;
        this.chains = new EnumMap<>(chains);
        this.rateLimits = Map.copyOf(rateLimits);
        this.cacheTtl = new EnumMap<>(cacheTtl);
        this.staleness = staleness;
        this.clock = clock;
        chains.values().forEach(chain -> chain.forEach(provider -> providers.putIfAbsent(provider.name(), provider)));
        providers.values().forEach(provider -> statuses.put(provider.name(), new ProviderStatus(provider.name(), provider.live(),
                provider.isConfigured(), provider.isConfigured() ? "UNUSED" : "NOT_CONFIGURED", null)));
    }

    @Override
    public Sourced<Quote> quote(InstrumentId instrument) {
        Instrument resolved = catalog.get(instrument);
        return fetch(DataKind.QUOTE, instrument.value(), provider -> provider.quote(resolved), Quote::provenance);
    }

    @Override
    public Sourced<PriceHistory> dailyCloses(InstrumentId instrument, int days) {
        requireDays(days, MAX_DAYS);
        Instrument resolved = catalog.get(instrument);
        return fetch(DataKind.DAILY_CLOSES, instrument.value() + ":" + days, provider -> provider.dailyCloses(resolved, days)
                .filter(history -> history.size() > 0), PriceHistory::provenance);
    }

    @Override
    public Sourced<List<NewsItem>> news(InstrumentId instrument, int days) {
        requireDays(days, MAX_NEWS_DAYS);
        Instrument resolved = catalog.get(instrument);
        return fetch(DataKind.NEWS, instrument.value() + ":" + days, provider -> Optional.of(provider.news(resolved, days))
                .filter(items -> !items.isEmpty()), MarketDataService::newest);
    }

    @Override
    public Sourced<Fundamentals> fundamentals(InstrumentId instrument) {
        Instrument resolved = catalog.get(instrument);
        return fetch(DataKind.FUNDAMENTALS, instrument.value(), provider -> provider.fundamentals(resolved),
                Fundamentals::provenance);
    }

    @Override
    public List<ProviderStatus> providers() {
        return providers.keySet().stream().map(statuses::get).toList();
    }

    @SuppressWarnings("unchecked")
    private <T> Sourced<T> fetch(DataKind kind, String key, Function<MarketDataProvider, Optional<T>> call,
                                 Function<T, Provenance> provenanceOf) {
        String cacheKey = kind + "|" + key;
        Instant now = clock.instant();
        Cached cached = cache.get(cacheKey);
        if (cached != null && cached.expiresAt().isAfter(now)) {
            return (Sourced<T>) cached.value();
        }
        List<MarketDataProvider> chain = chains.getOrDefault(kind, List.of());
        for (int index = 0; index < chain.size(); index++) {
            MarketDataProvider provider = chain.get(index);
            boolean last = index == chain.size() - 1;
            if (!provider.isConfigured() || !last && coolingDown(provider, now)) {
                continue;
            }
            TokenBucket bucket = rateLimits.get(provider.name());
            if (!last && bucket != null && !bucket.tryAcquire()) {
                record(provider, "RATE_LIMITED", null);
                continue;
            }
            Optional<T> value = attempt(provider, call);
            if (value.isPresent()) {
                Provenance provenance = provenanceOf.apply(value.get());
                Sourced<T> sourced = new Sourced<>(value.get(), provenance.provider(),
                        staleness.freshness(kind, provenance, now), provenance.asOf());
                Duration ttl = cacheTtl.getOrDefault(kind, Duration.ZERO);
                if (!provenance.live() && ttl.compareTo(DEMO_FALLBACK_TTL) > 0) {
                    ttl = DEMO_FALLBACK_TTL;
                }
                cache.put(cacheKey, new Cached(sourced, now.plus(ttl)));
                record(provider, "OK", now);
                return sourced;
            }
        }
        throw new IllegalStateException("No market data provider answered for " + kind);
    }

    private <T> Optional<T> attempt(MarketDataProvider provider, Function<MarketDataProvider, Optional<T>> call) {
        try {
            Optional<T> value = call.apply(provider);
            if (value.isEmpty()) {
                record(provider, "NO_DATA", null);
            }
            return value;
        } catch (ProviderException failure) {
            record(provider, failure.reason().name(), null);
            if (failure.reason() != ProviderException.Reason.INVALID_PAYLOAD) {
                cooldowns.put(provider.name(), clock.instant().plus(OUTAGE_COOLDOWN));
            }
        } catch (RuntimeException fault) {
            LOG.log(System.Logger.Level.WARNING, "Market data provider {0} failed: {1}", provider.name(),
                    fault.getClass().getSimpleName());
            record(provider, "UNAVAILABLE", null);
            cooldowns.put(provider.name(), clock.instant().plus(OUTAGE_COOLDOWN));
        }
        return Optional.empty();
    }

    private boolean coolingDown(MarketDataProvider provider, Instant now) {
        Instant until = cooldowns.get(provider.name());
        return until != null && until.isAfter(now);
    }

    int cachedEntries() {
        return cache.size();
    }

    private void record(MarketDataProvider provider, String outcome, Instant success) {
        statuses.compute(provider.name(), (name, previous) -> new ProviderStatus(name, provider.live(), provider.isConfigured(),
                outcome, success != null ? success : previous == null ? null : previous.lastSuccessAt()));
    }

    private static Provenance newest(List<NewsItem> items) {
        return items.stream().map(NewsItem::provenance).max(Comparator.comparing(Provenance::asOf)).orElseThrow();
    }

    private static void requireDays(int days, int max) {
        if (days < 1 || days > max) {
            throw new InvalidRequestException("Days must be between 1 and " + max);
        }
    }

    private record Cached(Sourced<?> value, Instant expiresAt) {
    }
}
