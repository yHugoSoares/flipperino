package com.flipperino.market;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalSalesStoreTest {
    private static final Instant NOW = Instant.parse("2026-11-21T12:00:00Z");

    @TempDir
    Path directory;

    private static LocalSale sale(String id, long price, long soldAt) {
        return new LocalSale(
                id,
                "PET",
                "PET|FLYING_FISH|MYTHIC|100",
                "hash",
                "Flying Fish",
                "MYTHIC",
                LocalCategories.PET,
                price,
                soldAt);
    }

    @Test
    void deduplicatesAndPersistsSales() throws Exception {
        Path path = directory.resolve("sales.json");
        LocalSalesStore store = new LocalSalesStore(path);
        store.addAll(List.of(
                sale("a", 41_000_000, NOW.toEpochMilli()),
                sale("a", 41_000_000, NOW.toEpochMilli())), NOW);

        assertEquals(1, store.size());
        assertTrue(Files.exists(path));

        LocalSalesStore reloaded = new LocalSalesStore(path);
        assertEquals(1, reloaded.size());
        assertEquals(41_000_000L, reloaded.all().getFirst().price());
    }

    @Test
    void prunesSalesOlderThanRetention() throws Exception {
        Path path = directory.resolve("sales.json");
        LocalSalesStore store = new LocalSalesStore(path);
        store.addAll(List.of(
                sale("old", 1_000_000, NOW.minusSeconds(40L * 86_400).toEpochMilli()),
                sale("new", 2_000_000, NOW.toEpochMilli())), NOW);

        assertEquals(1, store.size());
        assertEquals("new", store.all().getFirst().auctionId());
    }

    @Test
    void malformedFileStartsEmpty() throws Exception {
        Path path = directory.resolve("sales.json");
        Files.writeString(path, "{ broken");

        LocalSalesStore store = new LocalSalesStore(path);

        assertEquals(0, store.size());
    }
}
