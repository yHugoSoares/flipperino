package com.flipperino.market;

import com.flipperino.config.FlipperinoConfig;
import com.flipperino.feed.Opportunity;
import java.util.Locale;
import java.util.Set;

/** Client-side filter rules shared by local scanning and alerts. */
public final class OpportunityFilter {
    private OpportunityFilter() {
    }

    public static boolean matches(Opportunity opportunity, FlipperinoConfig config) {
        if (opportunity == null || !opportunity.isValid()) {
            return false;
        }
        if (opportunity.netProfit() < config.minProfit) {
            return false;
        }
        if (opportunity.margin() < config.minMargin) {
            return false;
        }
        if (confidenceRank(opportunity.confidence())
                < confidenceRank(config.minConfidence)) {
            return false;
        }

        long cap = config.effectivePriceCap();
        if (cap > 0 && opportunity.buyPrice() > cap) {
            return false;
        }

        String itemId = opportunity.item().itemId().toUpperCase(Locale.ROOT);
        Set<String> blacklist = Set.copyOf(config.blacklist);
        Set<String> whitelist = Set.copyOf(config.whitelist);
        if (blacklist.contains(itemId)) {
            return false;
        }
        if (!whitelist.isEmpty() && !whitelist.contains(itemId)) {
            return false;
        }
        return config.categories.isEmpty()
                || config.categories.contains(opportunity.item().category());
    }

    public static int confidenceRank(String confidence) {
        return switch (confidence == null ? "" : confidence) {
            case "high" -> 2;
            case "med" -> 1;
            default -> 0;
        };
    }
}
