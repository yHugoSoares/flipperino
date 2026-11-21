package com.flipperino.alert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.flipperino.feed.Opportunity;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class AlertFormatterTest {
    private static final Instant NOW = Instant.parse("2026-11-21T12:00:00Z");

    private static Opportunity opportunity(long netProfit, String endsAt) {
        return new Opportunity(
                "opp_1",
                "auction-1",
                new Opportunity.ItemInfo(
                        "HYPERION",
                        "Heroic Hyperion",
                        "MYTHIC",
                        "DUNGEON_WEAPON",
                        "9f2c4a7d1e5b8c30"),
                4_200_000L,
                new Opportunity.Resale(5_100_000L, 5_600_000L, 6_100_000L),
                netProfit,
                0.311,
                "high",
                18.5,
                List.of("WEAK_COMPARABLES"),
                endsAt,
                "2026-11-21T12:00:00Z");
    }

    @Test
    void formatsCompactProfitAndFlags() {
        String text = AlertFormatter.format(opportunity(1_305_000L, "2026-11-21T12:12:00Z"), NOW);

        assertTrue(text.contains("Heroic Hyperion"));
        assertTrue(text.contains("buy 4.2M"));
        assertTrue(text.contains("sell ~5.6M"));
        assertTrue(text.contains("+1.3M (31%)"));
        assertTrue(text.contains("high"));
        assertTrue(text.contains("12m"));
        assertTrue(text.contains("!WEAK_COMPARABLES"));
    }

    @Test
    void formatsNegativeProfitWithAMinusSign() {
        String text = AlertFormatter.format(opportunity(-1_305_000L, "2026-11-21T13:00:00Z"), NOW);

        assertTrue(text.contains("-1.3M"));
    }

    @Test
    void remainingUsesReadableUnits() {
        assertEquals("ending", AlertFormatter.remaining(NOW.minusSeconds(1), NOW));
        assertEquals("<1m", AlertFormatter.remaining(NOW.plusSeconds(20), NOW));
        assertEquals("12m", AlertFormatter.remaining(NOW.plusSeconds(12 * 60), NOW));
        assertEquals("3h", AlertFormatter.remaining(NOW.plusSeconds(3 * 3600), NOW));
        assertEquals("2d", AlertFormatter.remaining(NOW.plusSeconds(2 * 86_400), NOW));
        assertEquals("?", AlertFormatter.remaining(null, NOW));
    }
}
