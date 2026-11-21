package com.flipperino.journal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.flipperino.TestOpportunities;
import com.flipperino.feed.Opportunity;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JournalManagerTest {
    private static final Instant BOUGHT = Instant.parse("2026-11-21T10:00:00Z");
    private static final Instant SOLD = Instant.parse("2026-11-21T20:00:00Z");

    @TempDir
    Path directory;

    @Test
    void logsMarksSoldAndPersists() {
        Path path = directory.resolve("journal.json");
        JournalManager manager = new JournalManager(path);
        Opportunity opportunity = TestOpportunities.make(
                "auction-a", 1_488_000L, 0.35, "high", 4_200_000L, "2026-11-22T10:00:00Z");

        assertTrue(manager.logPurchase(opportunity, BOUGHT));
        assertFalse(manager.logPurchase(opportunity, BOUGHT));
        assertEquals(1, manager.all().size());
        assertTrue(manager.hasEntry("auction-a"));

        JournalEntry entry = manager.all().getFirst();
        assertEquals(4_200_000L, entry.buyPrice);
        assertEquals(1_488_000L, entry.estimatedNetProfit);

        assertTrue(manager.markSold(entry.id, 5_600_000L, SOLD));
        JournalEntry sold = manager.find(entry.id);
        assertNotNull(sold);
        assertTrue(sold.isSold());
        assertEquals(1_288_000L, sold.realizedProfit());
        assertEquals(-200_000L, sold.estimateError());
        assertEquals(10.0, sold.holdHours(), 0.000001);

        JournalManager reloaded = new JournalManager(path);
        assertEquals(1, reloaded.all().size());
        assertTrue(reloaded.find(entry.id).isSold());

        assertTrue(reloaded.delete(entry.id));
        assertEquals(0, reloaded.all().size());
    }

    @Test
    void malformedFileStartsEmpty() throws IOException {
        Path path = directory.resolve("journal.json");
        Files.writeString(path, "{ broken");

        JournalManager manager = new JournalManager(path);

        assertEquals(0, manager.all().size());
    }
}
