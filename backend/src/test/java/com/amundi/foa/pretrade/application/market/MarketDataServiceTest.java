package com.amundi.foa.pretrade.application.market;

import static com.amundi.foa.pretrade.application.market.MarketTestKit.ASML;
import static com.amundi.foa.pretrade.application.market.MarketTestKit.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.amundi.foa.pretrade.application.InvalidRequestException;
import com.amundi.foa.pretrade.application.market.MarketTestKit.FakeProvider;
import com.amundi.foa.pretrade.application.market.MarketTestKit.MutableClock;
import com.amundi.foa.pretrade.domain.market.DataKind;
import com.amundi.foa.pretrade.domain.market.Freshness;
import com.amundi.foa.pretrade.domain.market.MarketDataProvider;
import com.amundi.foa.pretrade.domain.market.ProviderException;
import com.amundi.foa.pretrade.domain.market.Quote;
import com.amundi.foa.pretrade.domain.market.Sourced;
import com.amundi.foa.pretrade.domain.model.InstrumentId;
import com.amundi.foa.pretrade.domain.model.UnknownInstrumentException;
import java.time.Duration;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MarketDataServiceTest {

    private final MutableClock clock = new MutableClock();
    private final FakeProvider yahoo = new FakeProvider("yahoo", true);
    private final FakeProvider stooq = new FakeProvider("stooq", true);
    private final FakeProvider demo = new FakeProvider("demo", false);
    private final Map<String, TokenBucket> limits = new HashMap<>();

    private MarketDataService service(MarketDataProvider... chain) {
        Map<DataKind, List<MarketDataProvider>> chains = new EnumMap<>(DataKind.class);
        for (DataKind kind : DataKind.values()) {
            chains.put(kind, List.of(chain));
        }
        Map<DataKind, Duration> ttl = new EnumMap<>(DataKind.class);
        for (DataKind kind : DataKind.values()) {
            ttl.put(kind, Duration.ofSeconds(60));
        }
        return new MarketDataService(MarketTestKit.catalog(ASML), chains, limits, ttl, StalenessPolicy.defaults(), clock);
    }

    @Test
    void the_first_live_provider_answers_and_is_named() {
        Sourced<Quote> quote = service(yahoo, stooq, demo).quote(ASML.id());

        assertThat(quote.provider()).isEqualTo("yahoo");
        assertThat(quote.freshness()).isEqualTo(Freshness.LIVE);
        assertThat(stooq.calls).isEqualTo(0);
    }

    @Test
    void a_failing_provider_hands_over_to_the_next_one() {
        yahoo.failing(ProviderException.Reason.UNAVAILABLE);

        Sourced<Quote> quote = service(yahoo, stooq, demo).quote(ASML.id());

        assertThat(quote.provider()).isEqualTo("stooq");
        assertThat(yahoo.calls).isEqualTo(1);
    }

    @Test
    void a_provider_refusing_for_quota_or_without_data_hands_over_and_the_demo_answers_last() {
        yahoo.failing(ProviderException.Reason.QUOTA);
        stooq.empty();

        Sourced<Quote> quote = service(yahoo, stooq, demo).quote(ASML.id());

        assertThat(quote.provider()).isEqualTo("demo");
        assertThat(quote.freshness()).isEqualTo(Freshness.DEMO);
    }

    @Test
    void an_unconfigured_provider_is_skipped_without_being_called() {
        yahoo.configured = false;

        assertThat(service(yahoo, stooq, demo).quote(ASML.id()).provider()).isEqualTo("stooq");
        assertThat(yahoo.calls).isEqualTo(0);
    }

    @Test
    void an_unexpected_provider_fault_is_treated_like_an_outage() {
        yahoo.quotes = () -> {
            throw new IllegalStateException("parser bug");
        };

        assertThat(service(yahoo, demo).quote(ASML.id()).provider()).isEqualTo("demo");
    }

    @Test
    void a_quote_older_than_fifteen_minutes_is_stale() {
        yahoo.asOf = NOW.minus(Duration.ofMinutes(20));

        assertThat(service(yahoo, demo).quote(ASML.id()).freshness()).isEqualTo(Freshness.STALE);
    }

    @Test
    void each_kind_of_data_has_its_own_staleness_threshold() {
        yahoo.asOf = NOW.minus(Duration.ofHours(30));
        MarketDataService service = service(yahoo, demo);

        assertThat(service.dailyCloses(ASML.id(), 30).freshness()).isEqualTo(Freshness.LIVE);
        assertThat(service.news(ASML.id(), 7).freshness()).isEqualTo(Freshness.STALE);
        assertThat(service.fundamentals(ASML.id()).freshness()).isEqualTo(Freshness.LIVE);
    }

    @Test
    void repeated_requests_within_the_time_to_live_are_served_from_the_cache() {
        MarketDataService service = service(yahoo, demo);

        service.quote(ASML.id());
        service.quote(ASML.id());
        assertThat(yahoo.calls).isEqualTo(1);

        clock.advance(Duration.ofSeconds(61));
        service.quote(ASML.id());
        assertThat(yahoo.calls).isEqualTo(2);
    }

    @Test
    void a_provider_whose_rate_limit_is_spent_is_skipped_without_sending_the_request() {
        limits.put("yahoo", new TokenBucket(1, clock));
        MarketDataService service = service(yahoo, demo);

        service.dailyCloses(ASML.id(), 30);
        Sourced<?> second = service.dailyCloses(ASML.id(), 60);

        assertThat(yahoo.calls).isEqualTo(1);
        assertThat(second.provider()).isEqualTo("demo");
    }

    @Test
    void an_unknown_instrument_never_reaches_a_provider() {
        assertThatThrownBy(() -> service(yahoo, demo).quote(InstrumentId.of("NOPE")))
                .isInstanceOf(UnknownInstrumentException.class);
        assertThat(yahoo.calls).isEqualTo(0);
    }

    @Test
    void the_number_of_days_is_bounded() {
        assertThatThrownBy(() -> service(yahoo, demo).dailyCloses(ASML.id(), 0)).isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> service(yahoo, demo).dailyCloses(ASML.id(), MarketDataService.MAX_DAYS + 1))
                .isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void the_status_lists_each_provider_with_its_last_outcome_and_never_a_key() {
        yahoo.configured = false;
        stooq.failing(ProviderException.Reason.QUOTA);
        MarketDataService service = service(yahoo, stooq, demo);
        service.quote(ASML.id());

        List<ProviderStatus> status = service.providers();

        assertThat(status).extracting(ProviderStatus::provider).containsExactly("yahoo", "stooq", "demo");
        assertThat(status).extracting(ProviderStatus::configured).containsExactly(false, true, true);
        assertThat(status).extracting(ProviderStatus::lastOutcome).containsExactly("NOT_CONFIGURED", "QUOTA", "OK");
    }
}
