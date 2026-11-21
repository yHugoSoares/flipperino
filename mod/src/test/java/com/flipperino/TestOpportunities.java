package com.flipperino;

import com.flipperino.feed.Opportunity;
import java.util.List;

/** Shared test factory for opportunity payloads. */
public final class TestOpportunities {
    private TestOpportunities() {
    }

    public static Opportunity make(
            String id,
            long netProfit,
            double margin,
            String confidence,
            long buyPrice,
            String endsAt) {
        return new Opportunity(
                "opp_" + id,
                id,
                new Opportunity.ItemInfo(
                        "HYPERION",
                        "Heroic Hyperion " + id,
                        "MYTHIC",
                        "DUNGEON_WEAPON",
                        "9f2c4a7d1e5b8c30"),
                buyPrice,
                new Opportunity.Resale(buyPrice + 500_000, buyPrice + 1_000_000, buyPrice + 1_500_000),
                netProfit,
                margin,
                confidence,
                12.0,
                List.of(),
                endsAt,
                "2026-11-21T12:00:00Z");
    }
}
