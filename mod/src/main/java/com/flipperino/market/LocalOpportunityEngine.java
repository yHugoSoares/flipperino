package com.flipperino.market;

import com.flipperino.config.FlipperinoConfig;
import com.flipperino.feed.Opportunity;
import com.flipperino.journal.TradeFees;
import com.flipperino.rest.ValuationExplanation;
import com.flipperino.util.Coins;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Pure active-market + local-sold-history valuation. */
public final class LocalOpportunityEngine {
    public static final int MAX_RESULTS = 500;
    private static final String MODEL_VERSION = "local-hybrid-v1";
    private static final int WINDOW_HOURS = 168;
    private static final double HALF_LIFE_HOURS = 72.0;

    private LocalOpportunityEngine() {
    }

    public record Scan(
            List<Opportunity> opportunities,
            Map<String, ValuationExplanation> explanations) {
    }

    public static Scan evaluate(
            List<LocalItem> items,
            FlipperinoConfig config,
            Instant now,
            List<LocalSale> sales) {
        Map<String, List<LocalItem>> groups = new HashMap<>();
        for (LocalItem item : items) {
            groups.computeIfAbsent(item.marketKey(), ignored -> new ArrayList<>()).add(item);
        }

        Map<String, List<LocalSale>> salesByKey = new HashMap<>();
        for (LocalSale sale : sales) {
            Instant soldAt = sale.soldAt();
            if (soldAt.isAfter(now) || Duration.between(soldAt, now).toHours() > WINDOW_HOURS) {
                continue;
            }
            salesByKey.computeIfAbsent(sale.marketKey(), ignored -> new ArrayList<>()).add(sale);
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

            List<LocalSale> sold = salesByKey.getOrDefault(target.marketKey(), List.of());
            SoldStats stats = soldStats(sold, now);
            long resaleMedian = stats.count() == 0 ? nextPrice : Math.min(nextPrice, stats.median());
            long resaleLow = stats.count() == 0 ? nextPrice : Math.min(nextPrice, stats.low());
            long resaleHigh = stats.count() == 0 ? nextPrice : Math.min(nextPrice, stats.high());

            long listingFee = TradeFees.binListingFee(resaleMedian);
            long collectionTax = TradeFees.collectionTax(resaleMedian);
            long netResale = resaleMedian - listingFee - collectionTax;
            long profit = netResale - target.buyPrice();
            if (profit <= 0) {
                continue;
            }

            double margin = (double) profit / target.buyPrice();
            int depth = group.size();
            String confidence = confidence(stats, depth, margin);
            List<String> flags = flags(stats, depth, resaleLow, resaleMedian, resaleHigh);
            double holdHours = holdHours(stats, depth);
            Instant updatedAt = now;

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
                    new Opportunity.Resale(resaleLow, resaleMedian, resaleHigh),
                    profit,
                    margin,
                    confidence,
                    holdHours,
                    flags,
                    target.endsAt() == null ? null : target.endsAt().toString(),
                    updatedAt.toString());

            if (!OpportunityFilter.matches(opportunity, config)) {
                continue;
            }

            opportunities.add(opportunity);
            explanations.put(target.auctionId(), explanation(
                    opportunity,
                    nextPrice,
                    depth,
                    stats,
                    listingFee,
                    collectionTax,
                    netResale,
                    flags,
                    now));
        }

        opportunities.sort(Comparator.comparingLong(Opportunity::netProfit).reversed());
        if (opportunities.size() > MAX_RESULTS) {
            opportunities = new ArrayList<>(opportunities.subList(0, MAX_RESULTS));
        }
        return new Scan(List.copyOf(opportunities), Map.copyOf(explanations));
    }

    private record SoldStats(
            int count,
            long low,
            long median,
            long high,
            double relativeIqr,
            double newestAgeHours) {
    }

    private static SoldStats soldStats(List<LocalSale> sales, Instant now) {
        if (sales.isEmpty()) {
            return new SoldStats(0, 0, 0, 0, 0, Double.POSITIVE_INFINITY);
        }
        List<LocalSale> sorted = new ArrayList<>(sales);
        sorted.sort(Comparator.comparingLong(LocalSale::soldAtEpochMillis));
        List<Long> prices = new ArrayList<>();
        List<Double> weights = new ArrayList<>();
        double newestAge = 0;
        for (LocalSale sale : sorted) {
            double age = Duration.between(sale.soldAt(), now).toSeconds() / 3600.0;
            prices.add(sale.price());
            weights.add(Math.pow(0.5, age / HALF_LIFE_HOURS));
            newestAge = Math.min(newestAge == 0 ? age : newestAge, age);
        }
        long low = weightedQuantile(prices, weights, 0.25);
        long median = weightedQuantile(prices, weights, 0.50);
        long high = weightedQuantile(prices, weights, 0.75);
        double iqr = median > 0 ? (double) (high - low) / median : Double.POSITIVE_INFINITY;
        return new SoldStats(sorted.size(), low, median, high, iqr, newestAge);
    }

    private static String confidence(SoldStats stats, int depth, double margin) {
        if (stats.count() >= 8
                && depth >= 4
                && margin >= 0.05
                && stats.newestAgeHours() <= 48
                && stats.relativeIqr() <= 0.25) {
            return "high";
        }
        if (stats.count() >= 3
                && depth >= 3
                && margin >= 0.02
                && stats.newestAgeHours() <= 72) {
            return "med";
        }
        return "low";
    }

    private static List<String> flags(
            SoldStats stats,
            int depth,
            long low,
            long median,
            long high) {
        List<String> flags = new ArrayList<>();
        if (stats.count() < 3 || depth < 3) {
            flags.add("LOW_VOLUME");
        }
        if (stats.count() < 5 || depth < 4) {
            flags.add("WEAK_COMPARABLES");
        }
        if (stats.count() > 0 && stats.newestAgeHours() > 48) {
            flags.add("STALE_DATA");
        }
        if (stats.count() >= 3 && stats.relativeIqr() > 0.5) {
            flags.add("PRICE_SPIKE");
        }
        return List.copyOf(flags);
    }

    private static double holdHours(SoldStats stats, int depth) {
        if (stats.count() >= 8) {
            return 12.0;
        }
        if (stats.count() >= 3 || depth >= 8) {
            return 36.0;
        }
        return 72.0;
    }

    private static ValuationExplanation explanation(
            Opportunity opportunity,
            long nextPrice,
            int depth,
            SoldStats stats,
            long listingFee,
            long collectionTax,
            long netResale,
            List<String> flags,
            Instant now) {
        List<String> reasoning = new ArrayList<>();
        reasoning.add(stats.count() == 0
                ? "No local sold BIN history for this cohort yet."
                : stats.count() + " local sold BIN sales in the last " + WINDOW_HOURS + "h");
        reasoning.add("Active depth: " + depth + "; next-cheapest BIN: "
                + Coins.compact(nextPrice) + " coins");
        if (stats.count() > 0) {
            reasoning.add("Recency-weighted sold range: " + Coins.compact(stats.low())
                    + " / " + Coins.compact(stats.median())
                    + " / " + Coins.compact(stats.high()) + " coins (p25/median/p75)");
        }
        reasoning.add("Resale estimate: " + Coins.compact(opportunity.resale().median())
                + " coins (capped by the next active BIN)");
        reasoning.add("Fees: " + Coins.compact(listingFee) + " listing + "
                + Coins.compact(collectionTax) + " collection = "
                + Coins.compact(listingFee + collectionTax));
        reasoning.add("Net profit: " + Coins.compact(netResale - opportunity.buyPrice())
                + " coins");
        reasoning.add("Confidence " + opportunity.confidence() + ".");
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
                new ValuationExplanation.Resale(
                        opportunity.resale().low(),
                        opportunity.resale().median(),
                        opportunity.resale().high()),
                new ValuationExplanation.Comparables(stats.count(), WINDOW_HOURS, true),
                opportunity.confidence(),
                flags,
                reasoning,
                MODEL_VERSION,
                now.toString());
    }

    private static long weightedQuantile(
            List<Long> values,
            List<Double> weights,
            double quantile) {
        List<Integer> order = new ArrayList<>();
        for (int index = 0; index < values.size(); index++) {
            order.add(index);
        }
        order.sort(Comparator.comparingLong(values::get));
        double total = weights.stream().mapToDouble(Double::doubleValue).sum();
        if (total <= 0) {
            return values.get(order.get(0));
        }
        double threshold = quantile * total;
        double cumulative = 0;
        for (int index : order) {
            cumulative += weights.get(index);
            if (cumulative >= threshold) {
                return values.get(index);
            }
        }
        return values.get(order.get(order.size() - 1));
    }
}
