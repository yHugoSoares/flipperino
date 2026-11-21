package com.flipperino.feed;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.flipperino.config.FlipperinoConfig;
import java.util.List;
import org.junit.jupiter.api.Test;

class FeedUrlTest {
    @Test
    void buildsDefaultFilterQuery() {
        FlipperinoConfig config = FlipperinoConfig.defaults();

        assertEquals(
                "ws://127.0.0.1:8000/ws/opportunities"
                        + "?min_profit=500000&min_margin=0.1&min_confidence=med&limit=100",
                FeedUrl.build(config));
    }

    @Test
    void includesCapsListsAndEncodesValues() {
        FlipperinoConfig config = FlipperinoConfig.defaults();
        config.maxPrice = 10_000_000L;
        config.purse = 5_000_000L;
        config.categories = List.of("PET", "DUNGEON_ARMOR");
        config.blacklist = List.of("HYPERION");
        config.whitelist = List.of("GOLDEN_DRAGON");

        String url = FeedUrl.build(config);

        assertEquals(
                "ws://127.0.0.1:8000/ws/opportunities"
                        + "?min_profit=500000&min_margin=0.1&min_confidence=med"
                        + "&max_price=10000000&purse=5000000"
                        + "&categories=PET%2CDUNGEON_ARMOR&blacklist=HYPERION"
                        + "&whitelist=GOLDEN_DRAGON&limit=100",
                url);
    }

    @Test
    void appendsToAnExistingQuery() {
        FlipperinoConfig config = FlipperinoConfig.defaults();
        config.serverUrl = "ws://example.test/feed?token=abc";

        String url = FeedUrl.build(config);

        assertEquals(
                "ws://example.test/feed?token=abc"
                        + "&min_profit=500000&min_margin=0.1&min_confidence=med&limit=100",
                url);
    }
}
