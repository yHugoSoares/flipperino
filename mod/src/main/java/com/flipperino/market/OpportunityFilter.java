package com.flipperino.market;

import com.flipperino.config.FlipFilters;
import com.flipperino.config.FlipperinoConfig;
import com.flipperino.feed.Opportunity;
import java.util.Locale;

/** Client-side filter rules shared by local scanning and alerts. */
public final class OpportunityFilter {
    private OpportunityFilter() {
    }

    public static boolean matches(Opportunity opportunity, FlipperinoConfig config) {
        return matches(opportunity, config, FlipFilters.fromConfig(config));
    }

    public static boolean matches(
            Opportunity opportunity,
            FlipperinoConfig config,
            FlipFilters filters) {
        if (opportunity == null || !opportunity.isValid()) {
            return false;
        }
        if (opportunity.netProfit() < filters.minProfit) {
            return false;
        }
        if (opportunity.margin() < filters.minMarginFraction()) {
            return false;
        }
        if (opportunity.volume() < filters.minVolume) {
            return false;
        }
        if (filters.blockHighCompetition && opportunity.activeDepth() > 10) {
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
        if (filters.maxCost > 0 && opportunity.buyPrice() > filters.maxCost) {
            return false;
        }

        String itemId = opportunity.item().itemId().toUpperCase(Locale.ROOT);
        if (filters.blacklist.contains(itemId)) {
            return false;
        }
        if (!filters.whitelist.isEmpty() && !filters.whitelist.contains(itemId)) {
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
