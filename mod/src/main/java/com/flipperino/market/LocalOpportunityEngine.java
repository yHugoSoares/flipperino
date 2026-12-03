package com.flipperino.market;

import com.flipperino.config.FlipFilters;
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

/**
 * Active-market valuation with local sold history as support.
 *
 * <p>Resale is anchored to the cheapest evidence available: the next active BIN when the exact
 * variant has competition, otherwise local sold comps, otherwise the median active price of the
 * same item family. A 1% undercut is applied because relisting at the exact competitor price
 * rarely sells.
 */
public final class LocalOpportunityEngine {
    public static final int MAX_RESULTS = 500;
    private static final String MODEL_VERSION = "local-hybrid-v2";
    private static final int WINDOW_HOURS = 168;
    private static final double HALF_LIFE_HOURS = 72.0;
    private static final double UNDERCUT = 0.01;
    private static final long MIN_COMP_PRICE = 1_000L;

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
        return evaluate(items, config, FlipFilters.fromConfig(config), now, sales);
    }

    public static Scan evaluate(
            List<LocalItem> items,
            FlipperinoConfig config,
            FlipFilters filters,
            Instant now,
            List<LocalSale> sales) {
        Map<String, List<LocalItem>> groups = new HashMap<>();
        Map<String, Integer> familyDepth = new HashMap<>();
        Map<String, List<Long>> familyPrices = new HashMap<>();
        for (LocalItem item : items) {
            groups.computeIfAbsent(item.marketKey(), ignored -> new ArrayList<>()).add(item);
            String family = familyKey(item);
            if (family != null) {
                familyDepth.merge(family, 1, Integer::sum);
                familyPrices.computeIfAbsent(family, ignored -> new ArrayList<>())
                        .add(item.buyPrice());
            }
        }

        Map<String, List<LocalSale>> salesByKey = new HashMap<>();
        Map<String, List<LocalSale>> salesByFamily = new HashMap<>();
        for (LocalSale sale : sales) {
            if (sale.price() < MIN_COMP_PRICE) {
                continue;
            }
            Instant soldAt = sale.soldAt();
            if (soldAt.isAfter(now) || Duration.between(soldAt, now).toHours() > WINDOW_HOURS) {
                continue;
            }
            salesByKey.computeIfAbsent(sale.marketKey(), ignored -> new ArrayList<>()).add(sale);
            String family = saleFamilyKey(sale);
            if (family != null) {
                salesByFamily.computeIfAbsent(family, ignored -> new ArrayList<>()).add(sale);
            }
        }

        List<Opportunity> opportunities = new ArrayList<>();
        Map<String, ValuationExplanation> explanations = new HashMap<>();

        for (List<LocalItem> group : groups.values()) {
            group.sort(Comparator.comparingLong(LocalItem::buyPrice)
                    .thenComparing(LocalItem::auctionId));
            LocalItem target = group.get(0);
            int depth = group.size();
            long nextPrice = depth >= 2 ? group.get(1).buyPrice() : 0L;

            String family = familyKey(target);
            int familyActive = family == null ? 0 : familyDepth.getOrDefault(family, 0);
            List<Long> familyActivePrices = family == null
                    ? List.of()
                    : familyPrices.getOrDefault(family, List.of());
            long familyMedian = median(familyActivePrices);
            double familyDispersion = dispersion(familyActivePrices);

            SoldStats cohort = soldStats(
                    salesByKey.getOrDefault(target.marketKey(), List.of()), now);
            SoldStats familySold = family == null
                    ? SoldStats.empty()
                    : soldStats(salesByFamily.getOrDefault(family, List.of()), now);

            List<Long> anchors = new ArrayList<>(3);
            if (nextPrice > 0 && filters.lbin) {
                anchors.add(nextPrice);
            }
            if (cohort.count() > 0) {
                anchors.add(cohort.median());
            }
            if (familySold.count() >= 3 && familySold.relativeIqr() <= 0.35) {
                anchors.add(familySold.median());
            }
            if (anchors.isEmpty()
                    && familyActive >= 10
                    && familyMedian > 0
                    && familyDispersion <= 0.35) {
                anchors.add(familyMedian);
            }
            if (anchors.isEmpty()) {
                continue;
            }

            long anchor = anchors.stream().mapToLong(Long::longValue).min().orElse(0);
            if (anchor > target.buyPrice() * 4L) {
                // A 4x gap is almost always a broken listing or a variant the hash missed.
                continue;
            }
            long resaleMedian = Math.max(1L, (long) (anchor * (1.0 - UNDERCUT)));
            if (resaleMedian <= target.buyPrice()) {
                continue;
            }

            SoldStats priceSpread = cohort.count() > 0 ? cohort : familySold;
            long resaleLow = priceSpread.count() > 0
                    ? Math.min(resaleMedian, priceSpread.low())
                    : resaleMedian;
            long resaleHigh = priceSpread.count() > 0
                    ? Math.min(resaleMedian, priceSpread.high())
                    : resaleMedian;

            long listingFee = TradeFees.binListingFee(resaleMedian);
            long collectionTax = TradeFees.collectionTax(resaleMedian);
            long netResale = resaleMedian - listingFee - collectionTax;
            long profit = netResale - target.buyPrice();
            if (profit <= 0) {
                continue;
            }

            double margin = (double) profit / target.buyPrice();
            String confidence = confidence(cohort, familySold, depth, familyActive, margin);
            List<String> flags = flags(cohort, familySold, depth, familyActive);
            double holdHours = holdHours(cohort, familySold, depth);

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
                    now.toString(),
                    nextPrice,
                    cohort.count() > 0 ? cohort.median() : familyMedian,
                    cohort.count(),
                    depth,
                    target.sellerUuid());

            if (!OpportunityFilter.matches(opportunity, config, filters)) {
                continue;
            }

            opportunities.add(opportunity);
            explanations.put(target.auctionId(), explanation(
                    opportunity,
                    nextPrice,
                    depth,
                    familyActive,
                    cohort,
                    familySold,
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

        static SoldStats empty() {
            return new SoldStats(0, 0, 0, 0, 0, Double.POSITIVE_INFINITY);
        }
    }

    private static String familyKey(LocalItem item) {
        if (item == null || item.itemId() == null || item.itemId().isBlank()) {
            return null;
        }
        if (LocalCategories.PET.equals(item.category())) {
            return null;
        }
        return item.itemId();
    }

    private static String saleFamilyKey(LocalSale sale) {
        if (sale == null || sale.itemId() == null || sale.itemId().isBlank()) {
            return null;
        }
        if (LocalCategories.PET.equals(sale.category())) {
            return null;
        }
        return sale.itemId();
    }

    private static SoldStats soldStats(List<LocalSale> sales, Instant now) {
        if (sales.isEmpty()) {
            return SoldStats.empty();
        }
        List<LocalSale> sorted = new ArrayList<>(sales);
        sorted.sort(Comparator.comparingLong(LocalSale::soldAtEpochMillis));
        List<Long> prices = new ArrayList<>();
        List<Double> weights = new ArrayList<>();
        double newestAge = Double.POSITIVE_INFINITY;
        for (LocalSale sale : sorted) {
            double age = Duration.between(sale.soldAt(), now).toSeconds() / 3600.0;
            age = Math.max(0.0, age);
            prices.add(sale.price());
            weights.add(Math.pow(0.5, age / HALF_LIFE_HOURS));
            newestAge = Math.min(newestAge, age);
        }
        long low = weightedQuantile(prices, weights, 0.25);
        long median = weightedQuantile(prices, weights, 0.50);
        long high = weightedQuantile(prices, weights, 0.75);
        double iqr = median > 0 ? (double) (high - low) / median : Double.POSITIVE_INFINITY;
        return new SoldStats(sorted.size(), low, median, high, iqr, newestAge);
    }

    private static String confidence(
            SoldStats cohort,
            SoldStats familySold,
            int depth,
            int familyActive,
            double margin) {
        if (cohort.count() >= 3
                && depth >= 5
                && margin >= 0.05
                && cohort.newestAgeHours() <= 48
                && cohort.relativeIqr() <= 0.30) {
            return "high";
        }
        if (depth >= 3 && margin >= 0.03) {
            return "med";
        }
        if (depth >= 2 && familyActive >= 10 && margin >= 0.05) {
            return "med";
        }
        if (depth >= 1 && familyActive >= 15 && familySold.count() >= 2 && margin >= 0.08) {
            return "med";
        }
        return "low";
    }

    private static List<String> flags(
            SoldStats cohort,
            SoldStats familySold,
            int depth,
            int familyActive) {
        List<String> flags = new ArrayList<>();
        if (depth == 1) {
            flags.add("SINGLE_COMPETITOR");
        } else if (depth < 3) {
            flags.add("THIN_COMPETITORS");
        }
        if (familyActive < 10) {
            flags.add("LOW_LIQUIDITY");
        }
        if (cohort.count() == 0 && familySold.count() < 3) {
            flags.add("NO_SOLD_HISTORY");
        }
        if (cohort.count() > 0 && cohort.newestAgeHours() > 48) {
            flags.add("STALE_DATA");
        }
        if (cohort.count() >= 3 && cohort.relativeIqr() > 0.5) {
            flags.add("PRICE_SPIKE");
        }
        return List.copyOf(flags);
    }

    private static double holdHours(SoldStats cohort, SoldStats familySold, int depth) {
        if (cohort.count() >= 8) {
            return 12.0;
        }
        if (cohort.count() >= 3 || familySold.count() >= 8) {
            return 36.0;
        }
        if (depth >= 8) {
            return 24.0;
        }
        return 72.0;
    }

    private static ValuationExplanation explanation(
            Opportunity opportunity,
            long nextPrice,
            int depth,
            int familyActive,
            SoldStats cohort,
            SoldStats familySold,
            long listingFee,
            long collectionTax,
            long netResale,
            List<String> flags,
            Instant now) {
        List<String> reasoning = new ArrayList<>();
        reasoning.add(depth >= 2
                ? "Active depth: " + depth + "; next-cheapest identical BIN: "
                        + Coins.compact(nextPrice) + " coins"
                : "Only one identical active listing; resale anchored to history");
        reasoning.add(cohort.count() == 0
                ? "No exact-variant sold history yet."
                : cohort.count() + " exact-variant sold BIN sales in the last "
                        + WINDOW_HOURS + "h");
        if (familySold.count() > 0) {
            reasoning.add(familySold.count() + " sales of the same item family support liquidity");
        }
        reasoning.add("Family active listings: " + familyActive);
        if (cohort.count() > 0) {
            reasoning.add("Recency-weighted sold range: " + Coins.compact(cohort.low())
                    + " / " + Coins.compact(cohort.median())
                    + " / " + Coins.compact(cohort.high()) + " coins (p25/median/p75)");
        }
        reasoning.add("Resale estimate: " + Coins.compact(opportunity.resale().median())
                + " coins, after a " + (int) (UNDERCUT * 100) + "% undercut");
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
                new ValuationExplanation.Comparables(cohort.count(), WINDOW_HOURS, true),
                opportunity.confidence(),
                flags,
                reasoning,
                MODEL_VERSION,
                now.toString());
    }

    private static long median(List<Long> values) {
        if (values.isEmpty()) {
            return 0L;
        }
        List<Long> sorted = new ArrayList<>(values);
        sorted.sort(Long::compareTo);
        int size = sorted.size();
        if (size % 2 == 1) {
            return sorted.get(size / 2);
        }
        return (sorted.get(size / 2 - 1) + sorted.get(size / 2)) / 2;
    }

    /** Interquartile range over the median; low means variants are priced alike. */
    private static double dispersion(List<Long> values) {
        if (values.size() < 4) {
            return Double.POSITIVE_INFINITY;
        }
        List<Long> sorted = new ArrayList<>(values);
        sorted.sort(Long::compareTo);
        long p25 = sorted.get((int) Math.floor((sorted.size() - 1) * 0.25));
        long p75 = sorted.get((int) Math.ceil((sorted.size() - 1) * 0.75));
        long mid = median(sorted);
        return mid <= 0 ? Double.POSITIVE_INFINITY : (double) (p75 - p25) / mid;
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
