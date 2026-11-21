package com.flipperino.feed;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.flipperino.TestOpportunities;
import java.util.List;
import org.junit.jupiter.api.Test;

class OpportunityStoreTest {
    @Test
    void replaceUpsertAndMergeUpdateTheVersion() {
        OpportunityStore store = new OpportunityStore();
        Opportunity a = TestOpportunities.make("a", 1_000_000L, 0.2, "med", 2_000_000L, "2026-11-21T14:00:00Z");
        Opportunity b = TestOpportunities.make("b", 2_000_000L, 0.3, "high", 3_000_000L, "2026-11-21T15:00:00Z");

        store.replace(List.of(a));
        assertEquals(1, store.size());
        assertEquals(1, store.version());

        store.upsert(b);
        assertEquals(2, store.size());
        assertEquals(2, store.version());

        Opportunity updated = TestOpportunities.make("a", 5_000_000L, 0.6, "high", 2_000_000L, "2026-11-21T14:00:00Z");
        store.merge(List.of(updated));
        assertEquals(2, store.size());
        assertEquals(5_000_000L, store.all().stream()
                .filter(item -> item.auctionId().equals("a"))
                .findFirst()
                .orElseThrow()
                .netProfit());
        assertEquals(3, store.version());
    }

    @Test
    void replaceDropsRemovedOpportunities() {
        OpportunityStore store = new OpportunityStore();
        store.replace(List.of(TestOpportunities.make(
                "a", 1_000_000L, 0.2, "med", 2_000_000L, "2026-11-21T14:00:00Z")));
        store.replace(List.of(TestOpportunities.make(
                "b", 1_000_000L, 0.2, "med", 2_000_000L, "2026-11-21T14:00:00Z")));

        assertEquals(1, store.size());
        assertEquals("b", store.all().getFirst().auctionId());
    }
}
