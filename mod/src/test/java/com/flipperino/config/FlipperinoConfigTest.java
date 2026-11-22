package com.flipperino.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class FlipperinoConfigTest {
    @Test
    void defaultsAreSane() {
        FlipperinoConfig config = FlipperinoConfig.defaults();

        assertEquals(FlipperinoConfig.DEFAULT_SERVER_URL, config.serverUrl);
        assertEquals("med", config.minConfidence);
        assertEquals("normal", config.chatDetail);
        assertTrue(config.categories.isEmpty());
        assertTrue(config.alertsEnabled);
    }

    @Test
    void dropsRetiredCategories() {
        FlipperinoConfig config = new FlipperinoConfig();
        config.categories = List.of("DUNGEON_ARMOR", "accessory", "DRILL");

        assertEquals(List.of("ACCESSORY", "DRILL"), config.normalize().categories);
    }

    @Test
    void normalizesInvalidValues() {
        FlipperinoConfig config = new FlipperinoConfig();
        config.serverUrl = "http://example.test";
        config.minMargin = 2.5;
        config.minConfidence = "CERTAIN";
        config.categories = List.of("pet", "PET", "unknown");
        config.blacklist = List.of(" hyperion ", "hyperion");
        config.alertCooldownSeconds = -5;
        config.maxAlertsPerMinute = 0;

        config.normalize();

        assertEquals(FlipperinoConfig.DEFAULT_SERVER_URL, config.serverUrl);
        assertEquals(1.0, config.minMargin);
        assertEquals("med", config.minConfidence);
        assertEquals(List.of("PET"), config.categories);
        assertEquals(List.of("HYPERION"), config.blacklist);
        assertEquals(0, config.alertCooldownSeconds);
        assertEquals(1, config.maxAlertsPerMinute);
    }

    @Test
    void chatDetailNormalizesToKnownStyles() {
        FlipperinoConfig config = new FlipperinoConfig();
        config.chatDetail = "SIMPLIFIED";
        assertEquals("simplified", config.normalize().chatDetail);
        config.chatDetail = "verbose";
        assertEquals("normal", config.normalize().chatDetail);
    }

    @Test
    void uiSettingsSurviveCopyAndNormalize() {
        FlipperinoConfig config = new FlipperinoConfig();
        config.chatAlerts = false;
        config.toastEnabled = false;
        config.toastSeconds = 200;
        config.hudScale = 10;
        config.colorblind = true;
        config.sort = "bogus";
        config.serverUrl = "ws://example.test/ws";

        FlipperinoConfig copy = config.copy();
        copy.normalize();

        assertTrue(!copy.chatAlerts && !copy.toastEnabled);
        assertEquals(60, copy.toastSeconds);
        assertEquals(75, copy.hudScale);
        assertTrue(copy.colorblind);
        assertEquals("profit", copy.sort);
        assertEquals("ws://example.test/ws", copy.serverUrl);
    }

    @Test
    void priceCapUsesTheLowerOfPurseAndMaxPrice() {
        FlipperinoConfig config = new FlipperinoConfig();
        config.maxPrice = 10_000_000L;
        config.purse = 5_000_000L;
        assertEquals(5_000_000L, config.effectivePriceCap());

        config.purse = 0L;
        assertEquals(10_000_000L, config.effectivePriceCap());

        config.maxPrice = 0L;
        assertEquals(0L, config.effectivePriceCap());
    }
}
