package com.flipperino.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.flipperino.feed.Opportunity;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class AlertViewModelTest {
    private static final Instant NOW = Instant.parse("2026-11-21T12:00:00Z");

    private static Opportunity opportunity(String updatedAt) {
        return new Opportunity(
                "local-a",
                "auction-a",
                new Opportunity.ItemInfo(
                        "HYPERION", "Heroic Hyperion", "MYTHIC", "DUNGEON_WEAPON", "hash"),
                10_000_000L,
                new Opportunity.Resale(11_000_000L, 12_000_000L, 13_000_000L),
                1_640_000L,
                0.164,
                "high",
                12.0,
                List.of("WEAK_COMPARABLES", "LOW_LIQUIDITY"),
                "2026-11-21T13:00:00Z",
                updatedAt);
    }

    @Test
    void computesTheProfitRangeAfterFees() {
        AlertViewModel view = AlertViewModel.from(opportunity("2026-11-21T12:00:00Z"), NOW);

        assertEquals(10_000_000L, view.buyPrice());
        assertEquals(670_000L, view.profitLow());
        assertEquals(1_640_000L, view.profitMedian());
        assertEquals(2_610_000L, view.profitHigh());
        assertEquals(240_000L, view.listingFee());
        assertEquals(120_000L, view.collectionTax());
        assertEquals(0.164, view.margin(), 0.0001);
        assertEquals(3_600L, view.endsInSeconds());
    }

    @Test
    void resaleAndProfitRangesAreNormalized() {
        Opportunity skewed = new Opportunity(
                "local-a", "auction-a",
                new Opportunity.ItemInfo("ITEM", "Item", "MYTHIC", "ACCESSORY", "hash"),
                115_000_000L,
                new Opportunity.Resale(42_400_000L, 149_000_000L, 80_000_000L),
                28_300_000L, 0.25, "med", 12.0, List.of(),
                "2026-11-21T13:00:00Z", "2026-11-21T12:00:00Z");

        AlertViewModel view = AlertViewModel.from(skewed, NOW);

        assertEquals(42_400_000L, view.resaleLow());
        assertEquals(149_000_000L, view.resaleMedian());
        assertEquals(149_000_000L, view.resaleHigh());
        assertTrue(view.profitHigh() >= view.profitMedian());
        assertTrue(view.profitLow() <= view.profitMedian());
    }

    @Test
    void flagsStaleDataAfterThreeMinutes() {
        assertFalse(AlertViewModel.isStale(
                opportunity("2026-11-21T11:58:30Z"), NOW));
        assertTrue(AlertViewModel.isStale(
                opportunity("2026-11-21T11:56:00Z"), NOW));
    }

    @Test
    void unknownTimestampsAreNotStale() {
        AlertViewModel view = AlertViewModel.from(opportunity(null), NOW);

        assertEquals(-1L, view.dataAgeSeconds());
        assertFalse(view.isStale());
    }

    @Test
    void mapsConfidenceAndWarningsToLanguageKeys() {
        AlertViewModel view = AlertViewModel.from(opportunity("2026-11-21T12:00:00Z"), NOW);

        assertEquals("flipperino.confidence.high", view.confidenceKey());
        assertEquals("flipperino.warning.weak_comparables",
                view.warningKey("WEAK_COMPARABLES"));
        assertEquals("flipperino.warning.unknown", view.warningKey("SOMETHING_NEW"));
    }
}
