package com.amundi.foa.pretrade.application.market;

import static org.assertj.core.api.Assertions.assertThat;

import com.amundi.foa.pretrade.application.market.MarketTestKit.MutableClock;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class TokenBucketTest {

    @Test
    void calls_beyond_the_per_minute_capacity_are_refused_until_tokens_refill() {
        MutableClock clock = new MutableClock();
        TokenBucket bucket = new TokenBucket(2, clock);

        assertThat(bucket.tryAcquire()).isTrue();
        assertThat(bucket.tryAcquire()).isTrue();
        assertThat(bucket.tryAcquire()).isFalse();

        clock.advance(Duration.ofSeconds(30));
        assertThat(bucket.tryAcquire()).isTrue();
        assertThat(bucket.tryAcquire()).isFalse();
    }
}
