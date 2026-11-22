package com.flipperino.ui;

import com.flipperino.feed.Opportunity;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/** Pure sorting/filtering for the flip list so it can be tested without a game client. */
public final class OpportunityListModel {
    private static final int HIGH = 2;
    private static final int MED = 1;

    public enum Sort {
        PROFIT("Profit", "profit"),
        MARGIN("Margin", "margin"),
        CONFIDENCE("Confidence", "confidence"),
        ENDING("Ending", "ending"),
        PRICE("Price", "price"),
        NAME("Item", "name"),
        AGE("Age", "age");

        private final String label;
        private final String key;

        Sort(String label, String key) {
            this.label = label;
            this.key = key;
        }

        public String label() {
            return label;
        }

        public String key() {
            return key;
        }

        public Sort next() {
            Sort[] values = values();
            return values[(ordinal() + 1) % values.length];
        }

        public static Sort fromKey(String key) {
            for (Sort value : values()) {
                if (value.key.equals(key)) {
                    return value;
                }
            }
            return PROFIT;
        }
    }

    private OpportunityListModel() {
    }

    public static List<Opportunity> view(
            List<Opportunity> opportunities,
            Sort sort,
            boolean watchlistOnly,
            Set<String> watchlist) {
        List<Opportunity> items = new ArrayList<>();
        for (Opportunity opportunity : opportunities) {
            if (watchlistOnly && !watchlist.contains(opportunity.auctionId())) {
                continue;
            }
            items.add(opportunity);
        }

        Comparator<Opportunity> comparator = switch (sort) {
            case PROFIT -> Comparator.comparingLong(Opportunity::netProfit).reversed()
                    .thenComparing(Comparator.comparingDouble(Opportunity::margin).reversed());
            case MARGIN -> Comparator.comparingDouble(Opportunity::margin).reversed()
                    .thenComparing(Comparator.comparingLong(Opportunity::netProfit).reversed());
            case CONFIDENCE -> Comparator.comparingInt(OpportunityListModel::confidenceRank).reversed()
                    .thenComparing(Comparator.comparingLong(Opportunity::netProfit).reversed());
            case ENDING -> Comparator.comparing(
                    Opportunity::endsAtInstant,
                    Comparator.nullsLast(Comparator.naturalOrder()));
            case PRICE -> Comparator.comparingLong(Opportunity::buyPrice);
            case NAME -> Comparator.comparing(
                    opportunity -> opportunity.item().name() == null
                            ? ""
                            : opportunity.item().name().toLowerCase(java.util.Locale.ROOT));
            case AGE -> Comparator.comparing(
                    Opportunity::updatedAtInstant,
                    Comparator.nullsLast(Comparator.reverseOrder()));
        };
        items.sort(comparator);
        return items;
    }

    public static int confidenceRank(Opportunity opportunity) {
        return switch (opportunity.confidence()) {
            case "high" -> HIGH;
            case "med" -> MED;
            default -> 0;
        };
    }

    public static String watchKey(Opportunity opportunity) {
        return opportunity.auctionId();
    }

    public static Instant endsAt(Opportunity opportunity) {
        return opportunity.endsAtInstant();
    }
}
