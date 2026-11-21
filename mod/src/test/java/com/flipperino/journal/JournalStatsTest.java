package com.flipperino.journal;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class JournalStatsTest {
    private static final String START = "2026-11-21T00:00:00Z";

    private static JournalEntry open(long buyPrice, long estimatedProfit) {
        JournalEntry entry = new JournalEntry();
        entry.id = "open";
        entry.auctionId = "open";
        entry.itemName = "Open item";
        entry.buyPrice = buyPrice;
        entry.estimatedNetProfit = estimatedProfit;
        entry.boughtAt = START;
        return entry;
    }

    private static JournalEntry sold(
            String id,
            long buyPrice,
            long estimatedProfit,
            long salePrice,
            long holdHours) {
        JournalEntry entry = open(buyPrice, estimatedProfit);
        entry.id = id;
        entry.auctionId = id;
        entry.salePrice = salePrice;
        entry.soldAt = Instant.parse(START).plusSeconds(holdHours * 3600).toString();
        return entry;
    }

    @Test
    void aggregatesOpenAndSoldEntries() {
        JournalStats.Stats stats = JournalStats.compute(java.util.List.of(
                open(4_000_000L, 1_000_000L),
                sold("sold-1", 4_200_000L, 1_000_000L, 5_600_000L, 10),
                sold("sold-2", 2_000_000L, 500_000L, 2_000_000L, 2)));

        assertEquals(1, stats.openCount());
        assertEquals(4_000_000L, stats.openInvested());
        assertEquals(1_000_000L, stats.openEstimatedProfit());
        assertEquals(2, stats.soldCount());
        assertEquals(6_200_000L, stats.soldInvested());
        assertEquals(7_448_000L, stats.realizedRevenue());
        assertEquals(1_248_000L, stats.realizedProfit());
        assertEquals(1_248_000.0 / 6_200_000.0, stats.roi(), 0.000001);
        assertEquals(0.5, stats.winRate(), 0.000001);
        assertEquals(6.0, stats.averageHoldHours(), 0.000001);
        assertEquals(414_000.0, stats.meanAbsoluteEstimateError(), 0.000001);
        assertEquals(-126_000.0, stats.meanEstimateBias(), 0.000001);
    }

    @Test
    void emptyJournalIsAllZeroes() {
        JournalStats.Stats stats = JournalStats.compute(java.util.List.of());

        assertEquals(0, stats.openCount());
        assertEquals(0, stats.soldCount());
        assertEquals(0L, stats.realizedProfit());
        assertEquals(0.0, stats.roi());
        assertEquals(0.0, stats.winRate());
        assertEquals(0.0, stats.meanAbsoluteEstimateError());
    }
}
