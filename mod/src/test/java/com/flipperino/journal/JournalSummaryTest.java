package com.flipperino.journal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class JournalSummaryTest {
    private static JournalEntry entry(String category, long buy, boolean sold, long sale) {
        JournalEntry entry = new JournalEntry();
        entry.id = "id-" + category + "-" + sold + "-" + buy;
        entry.auctionId = "auction-" + buy;
        entry.itemId = "ITEM";
        entry.itemName = "Item, with comma";
        entry.tier = "MYTHIC";
        entry.category = category;
        entry.buyPrice = buy;
        entry.estimatedResale = buy + 500_000;
        entry.estimatedNetProfit = 300_000;
        entry.confidence = "high";
        entry.boughtAt = "2026-11-21T12:00:00Z";
        if (sold) {
            entry.soldAt = Instant.parse("2026-11-22T12:00:00Z").toString();
            entry.salePrice = sale;
        }
        return entry;
    }

    @Test
    void groupsOpenAndSoldTotalsByCategory() {
        List<JournalSummary.Category> categories = JournalSummary.byCategory(List.of(
                entry("ACCESSORY", 1_000_000, false, 0),
                entry("ACCESSORY", 2_000_000, true, 3_000_000),
                entry("PET", 500_000, true, 800_000)));

        assertEquals(2, categories.size());
        JournalSummary.Category accessory = categories.stream()
                .filter(category -> category.category().equals("ACCESSORY"))
                .findFirst()
                .orElseThrow();
        assertEquals(1, accessory.open());
        assertEquals(1, accessory.sold());
        assertEquals(1_000_000L, accessory.invested());
        assertTrue(accessory.realized() > 0);
    }

    @Test
    void csvHasHeaderAndEscapesCommas() {
        String csv = JournalSummary.toCsv(List.of(entry("ACCESSORY", 1_000_000, true, 2_000_000)));

        assertTrue(csv.startsWith("id,auction_id,item_id,item_name"));
        assertTrue(csv.contains("\"Item, with comma\""));
        assertEquals(2, csv.lines().count());
    }
}
