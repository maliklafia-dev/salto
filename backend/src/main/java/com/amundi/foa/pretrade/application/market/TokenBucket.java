package com.amundi.foa.pretrade.application.market;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Allows at most {@code callsPerMinute} calls per minute, refilled continuously.
 */
public final class TokenBucket {

    private static final double NANOS_PER_MINUTE = Duration.ofMinutes(1).toNanos();

    private final int capacity;
    private final Clock clock;
    private double tokens;
    private Instant last;

    public TokenBucket(int callsPerMinute, Clock clock) {
        if (callsPerMinute < 1) {
            throw new IllegalArgumentException("A rate limit allows at least one call per minute");
        }
        this.capacity = callsPerMinute;
        this.clock = clock;
        this.tokens = callsPerMinute;
        this.last = clock.instant();
    }

    public synchronized boolean tryAcquire() {
        Instant now = clock.instant();
        double elapsed = Math.max(0, Duration.between(last, now).toNanos());
        tokens = Math.min(capacity, tokens + elapsed / NANOS_PER_MINUTE * capacity);
        last = now;
        if (tokens < 1) {
            return false;
        }
        tokens -= 1;
        return true;
    }
}
