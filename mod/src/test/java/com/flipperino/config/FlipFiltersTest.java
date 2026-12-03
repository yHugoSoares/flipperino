package com.flipperino.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.flipperino.feed.Opportunity;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class FlipFiltersTest {
    private static Opportunity opportunity(
            long buyPrice,
            long profit,
            double margin,
            int volume,
            int depth) {
        return new Opportunity(
                "opp_1",
                "auction-1",
                new Opportunity.ItemInfo(
                        "HYPERION",
                        "Heroic Hyperion",
                        "MYTHIC",
                        "DUNGEON_WEAPON",
                        "9f2c4a7d1e5b8c30"),
                buyPrice,
                new Opportunity.Resale(buyPrice + 1_000_000, buyPrice + 2_000_000,
                        buyPrice + 3_000_000),
                profit,
                margin,
                "high",
                12.0,
                List.of(),
                Instant.parse("2026-11-21T13:00:00Z").toString(),
                Instant.parse("2026-11-21T12:00:00Z").toString(),
                buyPrice + 1_000_000,
                buyPrice + 2_000_000,
                volume,
                depth,
                "seller-uuid");
    }

    @Test
    void defaultsMatchTheSharedTemplate() {
        FlipFilters filters = FlipFilters.defaults();

        assertTrue(filters.lbin);
        assertTrue(filters.blockHighCompetition);
        assertEquals(2, filters.finders);
        assertTrue(filters.mod.soundOnFlip);
        assertTrue(filters.mod.chat);
        assertTrue(filters.visibility.estProfit);
        assertEquals(3, filters.visibility.extraFields);
        assertTrue(filters.visibility.links);
    }

    @Test
    void appliesAdvancedFilters() {
        FlipperinoConfig config = FlipperinoConfig.defaults();
        config.minConfidence = "low";

        FlipFilters filters = FlipFilters.defaults();
        filters.minProfit = 1_000_000L;
        filters.minProfitPercent = 20.0;
        filters.minVolume = 5;
        filters.maxCost = 2_000_000L;
        filters.blockHighCompetition = true;

        assertTrue(FlipFilters.defaults().matches(
                opportunity(1_000_000L, 500_000L, 0.5, 10, 2), config));
        assertFalse(filters.matches(opportunity(1_000_000L, 500_000L, 0.5, 10, 2), config));
        assertFalse(filters.matches(opportunity(1_000_000L, 1_500_000L, 0.5, 4, 2), config));
        assertFalse(filters.matches(opportunity(1_000_000L, 1_500_000L, 0.1, 10, 2), config));
        assertFalse(filters.matches(opportunity(3_000_000L, 1_500_000L, 0.5, 10, 2), config));
        assertFalse(filters.matches(opportunity(1_000_000L, 1_500_000L, 0.5, 10, 11), config));
        assertTrue(filters.matches(opportunity(1_000_000L, 1_500_000L, 0.5, 10, 2), config));
    }

    @Test
    void whitelistAndBlacklistAreNormalized() {
        FlipFilters filters = FlipFilters.defaults();
        filters.whitelist = List.of(" hyperion ");
        filters.blacklist = List.of("terminator");
        filters.normalize();

        assertEquals(List.of("HYPERION"), filters.whitelist);
        assertEquals(List.of("TERMINATOR"), filters.blacklist);
    }

    @Test
    void seedsLegacySettings() {
        FlipperinoConfig config = FlipperinoConfig.defaults();
        config.minProfit = 750_000L;
        config.minMargin = 0.15;
        config.maxPrice = 50_000_000L;
        config.whitelist = List.of("hyperion");

        FlipFilters filters = FlipFilters.fromConfig(config);

        assertEquals(750_000L, filters.minProfit);
        assertEquals(15.0, filters.minProfitPercent);
        assertEquals(50_000_000L, filters.maxCost);
        assertEquals(List.of("HYPERION"), filters.whitelist);
    }
}
