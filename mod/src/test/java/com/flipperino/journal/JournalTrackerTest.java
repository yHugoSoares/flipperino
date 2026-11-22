package com.flipperino.journal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.flipperino.config.FlipperinoConfig;
import com.flipperino.feed.Opportunity;
import com.flipperino.feed.OpportunityStore;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JournalTrackerTest {
    private static final Instant NOW = Instant.parse("2026-11-21T12:00:00Z");

    @TempDir
    Path directory;

    private static Opportunity opportunity() {
        return new Opportunity(
                "local-a",
                "auction-a",
                new Opportunity.ItemInfo("HYPERION", "Heroic Hyperion", "MYTHIC",
                        "DUNGEON_WEAPON", "hash"),
                10_000_000L,
                new Opportunity.Resale(11_000_000L, 12_000_000L, 13_000_000L),
                1_640_000L,
                0.164,
                "high",
                12.0,
                List.of(),
                "2027-11-21T13:00:00Z",
                NOW.toString());
    }

    private JournalManager journal() {
        return new JournalManager(directory.resolve("journal.json"));
    }

    private JournalTracker tracker(JournalManager journal, FlipperinoConfig config) {
        OpportunityStore store = new OpportunityStore();
        store.replace(List.of(opportunity()));
        return new JournalTracker(() -> config, store, journal);
    }

    @Test
    void logsMatchedPurchaseAndSale() {
        JournalManager journal = journal();
        JournalTracker tracker = tracker(journal, FlipperinoConfig.defaults());

        tracker.onGameMessage("You purchased Heroic Hyperion for 10,000,000 coins!");
        assertEquals(1, journal.all().size());
        assertEquals("auction-a", journal.all().getFirst().auctionId);

        tracker.onGameMessage("You sold Heroic Hyperion for 12,000,000 coins!");
        assertTrue(journal.all().getFirst().isSold());
        assertEquals(12_000_000L, journal.all().getFirst().salePrice);
    }

    @Test
    void logsExternalPurchasesWithoutAMatch() {
        JournalManager journal = journal();
        JournalTracker tracker = tracker(journal, FlipperinoConfig.defaults());

        tracker.onGameMessage("You purchased Enchanted Golden Apple for 500 coins!");

        assertEquals(1, journal.all().size());
        assertEquals("UNKNOWN", journal.all().getFirst().category);
    }

    @Test
    void respectsTheAutoJournalSetting() {
        JournalManager journal = journal();
        FlipperinoConfig config = FlipperinoConfig.defaults();
        config.autoJournal = false;
        JournalTracker tracker = tracker(journal, config);

        tracker.onGameMessage("You purchased Heroic Hyperion for 10,000,000 coins!");

        assertTrue(journal.all().isEmpty());
        assertFalse(config.autoJournal);
    }
}
