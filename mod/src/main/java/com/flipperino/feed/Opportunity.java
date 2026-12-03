package com.flipperino.feed;

import com.flipperino.util.AuctionIds;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;

/** One ranked opportunity as delivered by the backend. */
public record Opportunity(
        String id,
        String auctionId,
        ItemInfo item,
        long buyPrice,
        Resale resale,
        long netProfit,
        double margin,
        String confidence,
        double expectedHoldHours,
        List<String> riskFlags,
        String endsAt,
        String updatedAt,
        long secondLowestBin,
        long medianPrice,
        int volume,
        int activeDepth,
        String sellerUuid) {

    public Opportunity {
        riskFlags = riskFlags == null ? List.of() : List.copyOf(riskFlags);
        sellerUuid = sellerUuid == null ? "" : sellerUuid;
    }

    /** Backwards-compatible constructor for remote feed payloads without local metrics. */
    public Opportunity(
            String id,
            String auctionId,
            ItemInfo item,
            long buyPrice,
            Resale resale,
            long netProfit,
            double margin,
            String confidence,
            double expectedHoldHours,
            List<String> riskFlags,
            String endsAt,
            String updatedAt) {
        this(id, auctionId, item, buyPrice, resale, netProfit, margin, confidence,
                expectedHoldHours, riskFlags, endsAt, updatedAt, 0L, 0L, 0, 0, "");
    }

    public boolean isValid() {
        return id != null
                && !id.isBlank()
                && AuctionIds.isValid(auctionId)
                && item != null
                && item.itemId() != null
                && !item.itemId().isBlank()
                && resale != null
                && buyPrice >= 0
                && confidence != null
                && (confidence.equals("low")
                        || confidence.equals("med")
                        || confidence.equals("high"))
                && endsAtInstant() != null;
    }

    public Instant endsAtInstant() {
        if (endsAt == null || endsAt.isBlank()) {
            return null;
        }
        try {
            return OffsetDateTime.parse(endsAt).toInstant();
        } catch (DateTimeParseException first) {
            try {
                return Instant.parse(endsAt);
            } catch (DateTimeParseException second) {
                return null;
            }
        }
    }

    public Instant updatedAtInstant() {
        return parseInstant(updatedAt);
    }

    private static Instant parseInstant(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return OffsetDateTime.parse(value).toInstant();
        } catch (DateTimeParseException first) {
            try {
                return Instant.parse(value);
            } catch (DateTimeParseException second) {
                return null;
            }
        }
    }

    public record ItemInfo(
            String itemId,
            String name,
            String tier,
            String category,
            String featureHash) {
    }

    public record Resale(long low, long median, long high) {
    }
}
