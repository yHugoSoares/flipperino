package com.flipperino.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WatchlistManagerTest {
    @TempDir
    Path directory;

    @Test
    void togglesAndPersistsAuctionIds() {
        Path path = directory.resolve("watchlist.json");
        WatchlistManager manager = new WatchlistManager(path);

        assertTrue(manager.toggle("auction-a"));
        assertTrue(manager.toggle("auction-b"));
        assertTrue(manager.contains("auction-a"));

        WatchlistManager reloaded = new WatchlistManager(path);
        assertTrue(reloaded.contains("auction-a"));
        assertTrue(reloaded.contains("auction-b"));
        assertEquals(2, reloaded.size());

        assertFalse(reloaded.toggle("auction-a"));
        assertFalse(reloaded.contains("auction-a"));
    }

    @Test
    void malformedFileStartsEmpty() throws IOException {
        Path path = directory.resolve("watchlist.json");
        Files.writeString(path, "{ not json");

        WatchlistManager manager = new WatchlistManager(path);

        assertEquals(0, manager.size());
    }

    @Test
    void rejectsUnsafeAuctionIds() {
        WatchlistManager manager = new WatchlistManager(directory.resolve("watchlist.json"));

        assertFalse(manager.toggle("auction-1 /op attacker"));
        assertFalse(manager.toggle(""));
        assertEquals(0, manager.size());
    }
}
