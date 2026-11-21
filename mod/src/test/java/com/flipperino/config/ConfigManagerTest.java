package com.flipperino.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigManagerTest {
    @TempDir
    Path directory;

    @Test
    void createsDefaultsAndReloadsSavedValues() throws IOException {
        Path path = directory.resolve("flipperino.json");
        ConfigManager manager = new ConfigManager(path);

        assertTrue(Files.exists(path));
        assertEquals(500_000L, manager.get().minProfit);

        manager.get().minProfit = 1_234_567L;
        manager.get().doNotDisturb = true;
        manager.save();

        ConfigManager reloaded = new ConfigManager(path);
        assertEquals(1_234_567L, reloaded.get().minProfit);
        assertTrue(reloaded.get().doNotDisturb);
    }

    @Test
    void malformedFileFallsBackToDefaults() throws IOException {
        Path path = directory.resolve("flipperino.json");
        Files.writeString(path, "{ this is not json");

        ConfigManager manager = new ConfigManager(path);

        assertEquals(500_000L, manager.get().minProfit);
        assertEquals("med", manager.get().minConfidence);
    }
}
