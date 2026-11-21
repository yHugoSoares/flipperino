package com.flipperino.market;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.flipperino.config.FlipperinoConfig;
import com.flipperino.feed.Opportunity;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class LocalOpportunityEngineTest {
    private static final Instant NOW = Instant.parse("2026-11-21T12:00:00Z");

    private static LocalItem item(String id, long price, String hash) {
        return new LocalItem(
                id,
                "Test item " + id,
                "MYTHIC",
                LocalCategories.DUNGEON_WEAPON,
                "HYPERION",
                hash,
                hash,
                price,
                NOW.plusSeconds(3600));
    }

    private static LocalItem pet(String id, long price, String exactHash, String marketKey) {
        return new LocalItem(
                id,
                "Flying Fish " + id,
                "MYTHIC",
                LocalCategories.PET,
                "PET",
                exactHash,
                marketKey,
                price,
                NOW.plusSeconds(3600));
    }

    private static FlipperinoConfig config() {
        FlipperinoConfig config = FlipperinoConfig.defaults();
        config.minProfit = 0L;
        config.minMargin = 0.0;
        return config;
    }

    @Test
    void valuesTheCheapestAgainstTheNextCheapest() {
        List<LocalItem> items = List.of(
                item("a", 10_000_000, "hash"),
                item("b", 11_000_000, "hash"),
                item("c", 11_500_000, "hash"),
                item("d", 12_000_000, "hash"));

        LocalOpportunityEngine.Scan scan = LocalOpportunityEngine.evaluate(items, config(), NOW);

        assertEquals(1, scan.opportunities().size());
        Opportunity opportunity = scan.opportunities().getFirst();
        assertEquals("a", opportunity.auctionId());
        assertEquals(11_000_000L, opportunity.resale().median());
        assertEquals(670_000L, opportunity.netProfit());
        assertEquals("med", opportunity.confidence());
        assertTrue(scan.explanations().containsKey("a"));
    }

    @Test
    void lowConfidenceIsOptIn() {
        FlipperinoConfig config = config();
        config.minConfidence = "low";
        List<LocalItem> items = List.of(
                item("a", 10_000_000, "hash"),
                item("b", 11_000_000, "hash"));

        LocalOpportunityEngine.Scan scan = LocalOpportunityEngine.evaluate(items, config, NOW);

        assertEquals(1, scan.opportunities().size());
        assertEquals("low", scan.opportunities().getFirst().confidence());
    }

    @Test
    void defaultMediumConfidenceHidesThinTwoListingGroups() {
        List<LocalItem> items = List.of(
                item("a", 10_000_000, "hash"),
                item("b", 11_000_000, "hash"));

        LocalOpportunityEngine.Scan scan = LocalOpportunityEngine.evaluate(items, config(), NOW);

        assertTrue(scan.opportunities().isEmpty());
    }

    @Test
    void equalPriceIsNotAFlip() {
        FlipperinoConfig config = config();
        config.minConfidence = "low";
        List<LocalItem> items = List.of(
                item("a", 10_000_000, "hash"),
                item("b", 10_000_000, "hash"));

        LocalOpportunityEngine.Scan scan = LocalOpportunityEngine.evaluate(items, config, NOW);

        assertTrue(scan.opportunities().isEmpty());
    }

    @Test
    void petHeldItemDoesNotCreateAFakeMarketGap() {
        // 41M with a souvenir is not cheap when a 41.96M no-held copy exists.
        List<LocalItem> items = List.of(
                pet("held", 41_000_000, "hash-held", "PET|FLYING_FISH|MYTHIC|100"),
                pet("no-held", 41_960_000, "hash-no-held", "PET|FLYING_FISH|MYTHIC|100"),
                pet("other", 42_500_000, "hash-other", "PET|FLYING_FISH|MYTHIC|100"));

        LocalOpportunityEngine.Scan scan = LocalOpportunityEngine.evaluate(items, config(), NOW);

        assertTrue(scan.opportunities().isEmpty());
    }

    @Test
    void explanationContainsActiveMarketReasoning() {
        List<LocalItem> items = List.of(
                item("a", 10_000_000, "hash"),
                item("b", 11_000_000, "hash"),
                item("c", 11_500_000, "hash"),
                item("d", 12_000_000, "hash"));

        var explanation = LocalOpportunityEngine.evaluate(items, config(), NOW)
                .explanations()
                .get("a");

        assertTrue(explanation.reasoning().stream()
                .anyMatch(line -> line.contains("active identical BIN")));
        assertTrue(explanation.reasoning().stream()
                .anyMatch(line -> line.contains("Active-market scan")));
        assertEquals(4, explanation.comparables().count());
    }
}
