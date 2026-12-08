package io.github.teams4j.webhook.internal;

import java.time.Duration;
import java.util.function.LongSupplier;

/**
 * Paces requests at a fixed interval, with no burst and no idle credit. Thread-safe.
 *
 * <p>A webhook answers simultaneous requests {@code 202} and silently drops some, so pacing is what prevents loss.
 */
public final class TokenBucket {

    private static final double MIN_RATE = 1.0 / 86_400;

    private final long intervalNanos;
    private final LongSupplier nanoTime;

    private long nextFreeNanos;

    /** @param nanoTime a monotonic clock, {@code System::nanoTime} outside tests */
    public TokenBucket(double permitsPerSecond, LongSupplier nanoTime) {
        checkRate(permitsPerSecond);
        this.intervalNanos = (long) Math.ceil(1_000_000_000L / permitsPerSecond);
        this.nanoTime = nanoTime;
        this.nextFreeNanos = nanoTime.getAsLong();
    }

    /** Throws {@link IllegalArgumentException} unless the rate is between one a day and 1e9 a second. */
    public static void checkRate(double permitsPerSecond) {
        if (!(permitsPerSecond >= MIN_RATE && permitsPerSecond <= 1e9)) {
            throw new IllegalArgumentException(
                    "permitsPerSecond must be between " + MIN_RATE + " and 1e9 but was " + permitsPerSecond);
        }
    }

    /** Reserves a permit and returns how long to wait before using it; zero means now. */
    public synchronized Duration reserve() {
        long now = nanoTime.getAsLong();
        long grantAt = Math.max(nextFreeNanos, now);
        nextFreeNanos = grantAt + intervalNanos;
        return Duration.ofNanos(grantAt - now);
    }

    /** Takes a permit only if one is free now; returns zero if taken, otherwise the wait, with nothing reserved. */
    public synchronized Duration tryReserve() {
        long now = nanoTime.getAsLong();
        if (nextFreeNanos > now) {
            return Duration.ofNanos(nextFreeNanos - now);
        }
        nextFreeNanos = now + intervalNanos;
        return Duration.ZERO;
    }
}
