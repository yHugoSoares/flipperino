package com.flipperino.alert;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.flipperino.config.FlipperinoConfig;
import com.flipperino.feed.Opportunity;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class AlertPolicyTest {
    private static final Instant NOW = Instant.parse("2026-11-21T12:00:00Z");

    private static FlipperinoConfig config() {
        return FlipperinoConfig.defaults();
    }

    private static Opportunity opportunity(
            String id,
            long netProfit,
            double margin,
            String confidence,
            long buyPrice,
            String category) {
        return new Opportunity(
                id,
                "auction-" + id,
                new Opportunity.ItemInfo(
                        "HYPERION", "Heroic Hyperion", "MYTHIC", category, "9f2c4a7d1e5b8c30"),
                buyPrice,
                new Opportunity.Resale(buyPrice + 500_000, buyPrice + 1_000_000, buyPrice + 1_500_000),
                netProfit,
                margin,
                confidence,
                12.0,
                List.of(),
                "2026-11-21T13:00:00Z",
                "2026-11-21T12:00:00Z");
    }

    @Test
    void alertsOncePerOpportunity() {
        AlertPolicy policy = new AlertPolicy();
        FlipperinoConfig config = config();
        Opportunity item = opportunity("a", 2_000_000, 0.4, "high", 4_000_000, "DUNGEON_WEAPON");

        assertTrue(policy.allow(item, config, NOW));
        assertFalse(policy.allow(item, config, NOW.plusSeconds(60)));
    }

    @Test
    void snapshotPrimesWithoutAlerting() {
        AlertPolicy policy = new AlertPolicy();
        FlipperinoConfig config = config();
        Opportunity item = opportunity("a", 2_000_000, 0.4, "high", 4_000_000, "DUNGEON_WEAPON");

        policy.primeSnapshot(List.of(item), NOW);

        assertFalse(policy.allow(item, config, NOW.plusSeconds(1)));
    }

    @Test
    void doNotDisturbSuppressesAndMarksSeen() {
        AlertPolicy policy = new AlertPolicy();
        FlipperinoConfig config = config();
        config.doNotDisturb = true;
        Opportunity item = opportunity("a", 2_000_000, 0.4, "high", 4_000_000, "DUNGEON_WEAPON");

        assertFalse(policy.allow(item, config, NOW));
        config.doNotDisturb = false;
        assertFalse(policy.allow(item, config, NOW.plusSeconds(1)));
        assertTrue(policy.seenCount() == 1);
    }

    @Test
    void cooldownSpacesAlertsOut() {
        AlertPolicy policy = new AlertPolicy();
        FlipperinoConfig config = config();
        config.alertCooldownSeconds = 20;

        assertTrue(policy.allow(opportunity("a", 2_000_000, 0.4, "high", 4_000_000, "DUNGEON_WEAPON"), config, NOW));
        assertFalse(policy.allow(opportunity("b", 2_000_000, 0.4, "high", 4_000_000, "DUNGEON_WEAPON"), config, NOW.plusSeconds(5)));
        assertTrue(policy.allow(opportunity("b", 2_000_000, 0.4, "high", 4_000_000, "DUNGEON_WEAPON"), config, NOW.plusSeconds(25)));
    }

    @Test
    void rateLimitCapsAlertsPerMinute() {
        AlertPolicy policy = new AlertPolicy();
        FlipperinoConfig config = config();
        config.alertCooldownSeconds = 0;
        config.maxAlertsPerMinute = 2;

        assertTrue(policy.allow(opportunity("a", 2_000_000, 0.4, "high", 4_000_000, "DUNGEON_WEAPON"), config, NOW));
        assertTrue(policy.allow(opportunity("b", 2_000_000, 0.4, "high", 4_000_000, "DUNGEON_WEAPON"), config, NOW));
        assertFalse(policy.allow(opportunity("c", 2_000_000, 0.4, "high", 4_000_000, "DUNGEON_WEAPON"), config, NOW));
        assertTrue(policy.allow(opportunity("c", 2_000_000, 0.4, "high", 4_000_000, "DUNGEON_WEAPON"), config, NOW.plusSeconds(61)));
    }

    @Test
    void filtersMirrorTheServerQuery() {
        AlertPolicy policy = new AlertPolicy();
        FlipperinoConfig config = config();

        config.minProfit = 1_000_000;
        assertFalse(policy.allow(opportunity("a", 500_000, 0.9, "high", 1_000_000, "DUNGEON_WEAPON"), config, NOW));

        config = config();
        config.purse = 3_000_000;
        assertFalse(policy.allow(opportunity("b", 2_000_000, 0.9, "high", 4_000_000, "DUNGEON_WEAPON"), config, NOW));

        config = config();
        config.minConfidence = "high";
        assertFalse(policy.allow(opportunity("c", 2_000_000, 0.9, "med", 1_000_000, "DUNGEON_WEAPON"), config, NOW));

        config = config();
        config.categories = List.of("PET");
        assertFalse(policy.allow(opportunity("d", 2_000_000, 0.9, "high", 1_000_000, "DUNGEON_WEAPON"), config, NOW));

        config = config();
        config.blacklist = List.of("HYPERION");
        assertFalse(policy.allow(opportunity("e", 2_000_000, 0.9, "high", 1_000_000, "DUNGEON_WEAPON"), config, NOW));
    }
}
