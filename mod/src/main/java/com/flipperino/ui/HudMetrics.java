package com.flipperino.ui;

import java.util.Arrays;

/** Rolling frame-time samples for the HUD budget. Recording is allocation-free. */
public final class HudMetrics {
    private static final long[] SAMPLES = new long[600];
    private static int cursor;
    private static int count;

    private HudMetrics() {
    }

    public static synchronized void record(long nanos) {
        SAMPLES[cursor] = nanos;
        cursor = (cursor + 1) % SAMPLES.length;
        if (count < SAMPLES.length) {
            count++;
        }
    }

    public static synchronized Snapshot snapshot() {
        if (count == 0) {
            return new Snapshot(0.0, 0.0, 0);
        }
        long[] copy = Arrays.copyOf(SAMPLES, count);
        Arrays.sort(copy);
        long total = 0;
        for (long value : copy) {
            total += value;
        }
        double averageMs = total / (double) count / 1_000_000.0;
        long p99 = copy[(int) Math.min(count - 1, Math.floor(count * 0.99))];
        return new Snapshot(averageMs, p99 / 1_000_000.0, count);
    }

    public record Snapshot(double averageMs, double p99Ms, int frames) {
    }
}
