package com.flipperino.feed;

import java.util.function.DoubleSupplier;

/** Exponential backoff with jitter, capped so a long outage does not hammer the backend. */
public final class ReconnectPolicy {
    private final long baseMillis;
    private final long maxMillis;
    private int attempt;

    public ReconnectPolicy(long baseMillis, long maxMillis) {
        if (baseMillis <= 0 || maxMillis < baseMillis) {
            throw new IllegalArgumentException("invalid reconnect bounds");
        }
        this.baseMillis = baseMillis;
        this.maxMillis = maxMillis;
    }

    public static ReconnectPolicy defaults() {
        return new ReconnectPolicy(1_000L, 60_000L);
    }

    public long nextDelayMillis(DoubleSupplier jitter) {
        long base = delayForAttempt(attempt);
        attempt++;
        double factor = 0.8 + 0.4 * Math.max(0.0, Math.min(1.0, jitter.getAsDouble()));
        long jittered = (long) (base * factor);
        return Math.min(maxMillis, Math.max(1L, jittered));
    }

    public long delayForAttempt(int attempt) {
        int exponent = Math.min(Math.max(attempt, 0), 6);
        return Math.min(maxMillis, baseMillis << exponent);
    }

    public void reset() {
        attempt = 0;
    }

    public int attempt() {
        return attempt;
    }
}
