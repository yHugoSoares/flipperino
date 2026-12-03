package com.flipperino.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FilterManagerTest {
    @TempDir
    Path directory;

    @Test
    void createsTheTemplateAndReloadsEdits() throws Exception {
        Path file = directory.resolve(FilterManager.FILE_NAME);
        FilterManager manager = new FilterManager(file, FlipFilters.defaults());

        assertTrue(Files.exists(file));
        String json = Files.readString(file);
        assertTrue(json.contains("\"minProfitPercent\""));
        assertTrue(json.contains("\"visibility\""));
        assertTrue(json.contains("\"blockHighCompetition\""));

        Files.writeString(file, "{\"minProfit\":123,\"mod\":{\"shortNumbers\":true}}");
        FlipFilters reloaded = manager.reload();

        assertEquals(123L, reloaded.minProfit);
        assertTrue(reloaded.mod.shortNumbers);
        assertEquals(3, reloaded.visibility.extraFields);
    }

    @Test
    void createsFromTheLegacySettingsWhenTheFileIsMissing() {
        Path file = directory.resolve(FilterManager.FILE_NAME);
        FlipperinoConfig config = FlipperinoConfig.defaults();
        config.minProfit = 900_000L;
        config.minMargin = 0.12;
        config.maxPrice = 25_000_000L;

        FilterManager manager = new FilterManager(file, FlipFilters.fromConfig(config));

        assertEquals(900_000L, manager.get().minProfit);
        assertEquals(12.0, manager.get().minProfitPercent);
        assertEquals(25_000_000L, manager.get().maxCost);
    }
}
