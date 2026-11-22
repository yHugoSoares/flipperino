package com.flipperino.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.flipperino.feed.Opportunity;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class ToastManagerTest {
    private static AlertViewModel view(String auctionId) {
        Opportunity opportunity = new Opportunity(
                "local-" + auctionId,
                auctionId,
                new Opportunity.ItemInfo("HYPERION", "Heroic Hyperion", "MYTHIC",
                        "DUNGEON_WEAPON", "hash"),
                10_000_000L,
                new Opportunity.Resale(11_000_000L, 12_000_000L, 13_000_000L),
                1_640_000L,
                0.164,
                "high",
                12.0,
                List.of(),
                "2026-11-21T13:00:00Z",
                "2026-11-21T12:00:00Z");
        return AlertViewModel.from(opportunity, Instant.parse("2026-11-21T12:00:00Z"));
    }

    @Test
    void keepsAtMostThreeToastsAndNewestFirst() {
        ToastManager manager = new ToastManager();
        manager.push(view("a"), 10);
        manager.push(view("b"), 10);
        manager.push(view("c"), 10);
        manager.push(view("d"), 10);

        var active = manager.active(System.currentTimeMillis());
        assertEquals(3, active.size());
        assertEquals("d", active.getFirst().auctionId());
        assertTrue(active.stream().noneMatch(toast -> toast.auctionId().equals("a")));
    }

    @Test
    void deduplicatesTheSameAuction() {
        ToastManager manager = new ToastManager();
        manager.push(view("a"), 10);
        manager.push(view("a"), 10);

        assertEquals(1, manager.size());
    }

    @Test
    void expiresAndDismisses() {
        ToastManager manager = new ToastManager();
        manager.push(view("a"), 5);
        assertEquals(1, manager.size());

        assertTrue(manager.active(System.currentTimeMillis() + 6_000L).isEmpty());

        manager.push(view("b"), 10);
        manager.dismiss("b");
        assertTrue(manager.active(System.currentTimeMillis()).isEmpty());
    }
}
