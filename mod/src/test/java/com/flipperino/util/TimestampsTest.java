package com.flipperino.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class TimestampsTest {
    private static final Instant NOW = Instant.parse("2026-11-21T12:00:00Z");

    @Test
    void parsesOffsetAndInstantValues() {
        assertEquals(NOW, Timestamps.parse("2026-11-21T12:00:00Z"));
        assertEquals(NOW, Timestamps.parse("2026-11-21T13:00:00+01:00"));
    }

    @Test
    void unknownValuesAreNotStale() {
        assertNull(Timestamps.parse(null));
        assertNull(Timestamps.parse("not-a-time"));
        assertEquals(-1L, Timestamps.ageSeconds("not-a-time", NOW));
        assertFalse(Timestamps.isStale(null, NOW, 60));
    }

    @Test
    void ageAndStalenessUseTheFixedClock() {
        assertEquals(90L, Timestamps.ageSeconds("2026-11-21T11:58:30Z", NOW));
        assertTrue(Timestamps.isStale("2026-11-21T11:56:00Z", NOW, 180));
        assertFalse(Timestamps.isStale("2026-11-21T11:58:30Z", NOW, 180));
    }
}
