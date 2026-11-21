package com.flipperino.market;

import com.flipperino.config.FlipperinoConfig;
import com.flipperino.feed.Opportunity;
import com.flipperino.journal.TradeFees;
import com.flipperino.rest.ValuationExplanation;
import com.flipperino.util.Coins;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Pure active-market valuation: cheapest identical BIN vs the next-cheapest. */
public final class LocalOpportunityEngine {
    public static final int MAX_RESULTS = 500;
    private static final String MODEL_VERSION = "local-active-v1";

    private LocalOpportunityEngine() {
    }

    public record Scan(
            List<Opportunity> opportunities,
            Map<String, ValuationExplanation> explanations) {
    }

    public static Scan evaluate(
            List<LocalItem> items,
            FlipperinoConfig config,
            Instant now) {
        Map<String, List<LocalItem>> groups = new HashMap<>();
        for (LocalItem item : items) {
            groups.computeIfAbsent(item.featureHash(), ignored -> new ArrayList<>()).add(item);
        }

        List<Opportunity> opportunities = new ArrayList<>();
        Map<String, ValuationExplanation> explanations = new HashMap<>();

        for (List<LocalItem> group : groups.values()) {
            if (group.size() < 2) {
                continue;
            }
            group.sort(Comparator.comparingLong(LocalItem::buyPrice)
                    .thenComparing(LocalItem::auctionId));
            LocalItem target = group.get(0);
            long nextPrice = group.get(1).buyPrice();
            if (nextPrice <= target.buyPrice()) {
                continue;
            }

            long listingFee = TradeFees.binListingFee(nextPrice);
            long collectionTax = TradeFees.collectionTax(nextPrice);
            long netResale = nextPrice - listingFee - collectionTax;
            long profit = netResale - target.buyPrice();
            if (profit <= 0) {
                continue;
            }

            double margin = (double) profit / target.buyPrice();
            int depth = group.size();
            String confidence = confidence(depth, margin, nextPrice, target.buyPrice());
            List<String> flags = flags(depth, nextPrice, target.buyPrice());
            double holdHours = depth >= 10 ? 12.0 : depth >= 4 ? 36.0 : 72.0;
            String updatedAt = now.toString();

            Opportunity opportunity = new Opportunity(
                    "local_" + target.auctionId(),
                    target.auctionId(),
                    new Opportunity.ItemInfo(
                            target.itemId(),
                            target.itemName(),
                            target.tier(),
                            target.category(),
                            target.featureHash()),
                    target.buyPrice(),
                    new Opportunity.Resale(nextPrice, nextPrice, nextPrice),
                    profit,
                    margin,
                    confidence,
                    holdHours,
                    flags,
                    target.endsAt() == null ? null : target.endsAt().toString(),
                    updatedAt);

            if (!OpportunityFilter.matches(opportunity, config)) {
                continue;
            }

            opportunities.add(opportunity);
            explanations.put(target.auctionId(), explanation(
                    opportunity,
                    nextPrice,
                    listingFee,
                    collectionTax,
                    netResale,
                    depth,
                    flags,
                    now));
        }

        opportunities.sort(Comparator.comparingLong(Opportunity::netProfit).reversed());
        if (opportunities.size() > MAX_RESULTS) {
            opportunities = new ArrayList<>(opportunities.subList(0, MAX_RESULTS));
        }
        return new Scan(List.copyOf(opportunities), Map.copyOf(explanations));
    }

    private static String confidence(int depth, double margin, long nextPrice, long buyPrice) {
        if (depth >= 10 && margin >= 0.05 && nextPrice <= buyPrice * 1.5) {
            return "high";
        }
        if (depth >= 4 && margin >= 0.02) {
            return "med";
        }
        return "low";
    }

    private static List<String> flags(int depth, long nextPrice, long buyPrice) {
        List<String> flags = new ArrayList<>();
        if (depth < 4) {
            flags.add("LOW_VOLUME");
        }
        if (depth < 6) {
            flags.add("WEAK_COMPARABLES");
        }
        if (nextPrice > buyPrice * 1.5) {
            flags.add("PRICE_SPIKE");
        }
        return List.copyOf(flags);
    }

    private static ValuationExplanation explanation(
            Opportunity opportunity,
            long resale,
            long listingFee,
            long collectionTax,
            long netResale,
            int depth,
            List<String> flags,
            Instant now) {
        List<String> reasoning = new ArrayList<>();
        reasoning.add(depth + " active identical BIN listings");
        reasoning.add("Next-cheapest BIN: " + Coins.compact(resale) + " coins");
        reasoning.add("Fees at next-cheapest: " + Coins.compact(listingFee) + " listing + "
                + Coins.compact(collectionTax) + " collection = "
                + Coins.compact(listingFee + collectionTax));
        reasoning.add("Net profit: " + Coins.compact(netResale - opportunity.buyPrice()) + " coins");
        reasoning.add("Active-market scan only; sold history is not used yet.");
        reasoning.add("Risk flags: " + (flags.isEmpty() ? "none" : String.join(", ", flags)));

        return new ValuationExplanation(
                opportunity.auctionId(),
                opportunity.item().itemId(),
                opportunity.item().featureHash(),
                opportunity.buyPrice(),
                new ValuationExplanation.Fees(
                        listingFee,
                        collectionTax,
                        listingFee + collectionTax),
                new ValuationExplanation.Resale(resale, resale, resale),
                new ValuationExplanation.Comparables(depth, 1, false),
                opportunity.confidence(),
                flags,
                reasoning,
                MODEL_VERSION,
                now.toString());
    }
}
