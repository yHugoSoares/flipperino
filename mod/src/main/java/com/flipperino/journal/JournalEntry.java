package com.flipperino.journal;

import com.flipperino.feed.Opportunity;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** One manually confirmed purchase, optionally marked sold. */
public final class JournalEntry {
    public String id = UUID.randomUUID().toString();
    public String auctionId;
    public String itemId;
    public String itemName;
    public String tier;
    public String category;
    public String featureHash;
    public long buyPrice;
    public long estimatedResale;
    public long estimatedNetProfit;
    public String confidence;
    public List<String> riskFlags = new ArrayList<>();
    public String boughtAt;
    public String soldAt;
    public long salePrice;

    public static JournalEntry fromOpportunity(Opportunity opportunity, Instant now) {
        JournalEntry entry = new JournalEntry();
        entry.auctionId = opportunity.auctionId();
        entry.itemId = opportunity.item().itemId();
        entry.itemName = opportunity.item().name();
        entry.tier = opportunity.item().tier();
        entry.category = opportunity.item().category();
        entry.featureHash = opportunity.item().featureHash();
        entry.buyPrice = opportunity.buyPrice();
        entry.estimatedResale = opportunity.resale().median();
        entry.estimatedNetProfit = opportunity.netProfit();
        entry.confidence = opportunity.confidence();
        entry.riskFlags = new ArrayList<>(opportunity.riskFlags());
        entry.boughtAt = now.toString();
        return entry;
    }

    public boolean isSold() {
        return soldAt != null && !soldAt.isBlank() && salePrice > 0;
    }

    public Instant boughtInstant() {
        return parse(boughtAt);
    }

    public Instant soldInstant() {
        return parse(soldAt);
    }

    public double holdHours() {
        if (!isSold()) {
            return 0.0;
        }
        Instant start = boughtInstant();
        Instant end = soldInstant();
        if (start == null || end == null || !end.isAfter(start)) {
            return 0.0;
        }
        return Duration.between(start, end).toSeconds() / 3600.0;
    }

    public long realizedRevenue() {
        return TradeFees.net(salePrice);
    }

    public long realizedProfit() {
        return realizedRevenue() - buyPrice;
    }

    public long estimateError() {
        return realizedProfit() - estimatedNetProfit;
    }

    private static Instant parse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException exception) {
            return null;
        }
    }
}
