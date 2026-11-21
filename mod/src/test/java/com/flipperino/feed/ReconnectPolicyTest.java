package com.flipperino.feed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ReconnectPolicyTest {
    @Test
    void delaysDoubleUntilTheCap() {
        ReconnectPolicy policy = new ReconnectPolicy(1_000L, 60_000L);

        assertEquals(1_000L, policy.delayForAttempt(0));
        assertEquals(2_000L, policy.delayForAttempt(1));
        assertEquals(4_000L, policy.delayForAttempt(2));
        assertEquals(8_000L, policy.delayForAttempt(3));
        assertEquals(16_000L, policy.delayForAttempt(4));
        assertEquals(32_000L, policy.delayForAttempt(5));
        assertEquals(60_000L, policy.delayForAttempt(6));
        assertEquals(60_000L, policy.delayForAttempt(20));
    }

    @Test
    void jitterStaysWithinBounds() {
        ReconnectPolicy low = new ReconnectPolicy(1_000L, 60_000L);
        ReconnectPolicy high = new ReconnectPolicy(1_000L, 60_000L);

        assertEquals(800L, low.nextDelayMillis(() -> 0.0));
        assertEquals(1_200L, high.nextDelayMillis(() -> 1.0));
        assertEquals(1, low.attempt());
    }

    @Test
    void resetRestartsTheSequence() {
        ReconnectPolicy policy = new ReconnectPolicy(1_000L, 60_000L);
        policy.nextDelayMillis(() -> 0.5);
        policy.nextDelayMillis(() -> 0.5);
        policy.reset();

        assertEquals(0, policy.attempt());
        assertEquals(1_000L, policy.nextDelayMillis(() -> 0.5));
    }

    @Test
    void cappedDelaysNeverExceedTheMaximum() {
        ReconnectPolicy policy = new ReconnectPolicy(1_000L, 10_000L);
        for (int attempt = 0; attempt < 20; attempt++) {
            long delay = policy.nextDelayMillis(() -> 1.0);
            assertTrue(delay <= 10_000L);
        }
    }
}
