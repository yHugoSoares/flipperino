package com.flipperino.ui;

import com.flipperino.feed.Opportunity;
import com.flipperino.journal.TradeFees;
import com.flipperino.util.Timestamps;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Immutable presentation state for a chat alert. All arithmetic happens here so the renderer only
 * formats values.
 */
public record AlertViewModel(
        String auctionId,
        String itemName,
        long buyPrice,
        long resaleLow,
        long resaleMedian,
        long resaleHigh,
        long profitLow,
        long profitMedian,
        long profitHigh,
        long listingFee,
        long collectionTax,
        double margin,
        String confidence,
        List<String> warnings,
        long dataAgeSeconds,
        Long endsInSeconds,
        long lowestBin,
        long secondLowestBin,
        long medianPrice,
        int volume,
        int activeDepth,
        String sellerUuid) {

    public AlertViewModel {
        sellerUuid = sellerUuid == null ? "" : sellerUuid;
    }

    public static final long STALE_AFTER_SECONDS = 180L;
    private static final int MAX_NAME_LENGTH = 52;

    public static AlertViewModel from(Opportunity opportunity, Instant now) {
        long buy = opportunity.buyPrice();
        long low = opportunity.resale().low();
        long med = opportunity.resale().median();
        long high = opportunity.resale().high();

        long listingFee = TradeFees.binListingFee(med);
        long collectionTax = TradeFees.collectionTax(med);
        long profitLow = Math.min(net(low), Math.min(net(med), net(high))) - buy;
        long profitMedian = net(med) - buy;
        long profitHigh = Math.max(net(low), Math.max(net(med), net(high))) - buy;
        long resaleLow = Math.min(low, Math.min(med, high));
        long resaleHigh = Math.max(low, Math.max(med, high));

        String name = opportunity.item().name();
        if (name == null || name.isBlank()) {
            name = opportunity.item().itemId();
        }
        if (name.length() > MAX_NAME_LENGTH) {
            name = name.substring(0, MAX_NAME_LENGTH - 3) + "...";
        }

        Long ends = opportunity.endsAtInstant() == null
                ? null
                : Duration.between(now, opportunity.endsAtInstant()).getSeconds();

        return new AlertViewModel(
                opportunity.auctionId(),
                name,
                buy,
                resaleLow,
                med,
                resaleHigh,
                profitLow,
                profitMedian,
                profitHigh,
                listingFee,
                collectionTax,
                buy > 0 ? (double) profitMedian / buy : 0.0,
                opportunity.confidence(),
                List.copyOf(opportunity.riskFlags()),
                dataAgeSeconds(opportunity, now),
                ends,
                buy,
                opportunity.secondLowestBin(),
                opportunity.medianPrice(),
                opportunity.volume(),
                opportunity.activeDepth(),
                opportunity.sellerUuid());
    }

    public boolean isStale() {
        return dataAgeSeconds >= 0 && dataAgeSeconds > STALE_AFTER_SECONDS;
    }

    public String confidenceKey() {
        return switch (confidence) {
            case "high" -> "flipperino.confidence.high";
            case "low" -> "flipperino.confidence.low";
            default -> "flipperino.confidence.med";
        };
    }

    public String warningKey(String code) {
        return switch (code) {
            case "LOW_VOLUME" -> "flipperino.warning.low_volume";
            case "WEAK_COMPARABLES" -> "flipperino.warning.weak_comparables";
            case "NO_SOLD_HISTORY" -> "flipperino.warning.no_sold_history";
            case "STALE_DATA" -> "flipperino.warning.stale_data";
            case "PRICE_SPIKE" -> "flipperino.warning.price_spike";
            case "SINGLE_COMPETITOR" -> "flipperino.warning.single_competitor";
            case "THIN_COMPETITORS" -> "flipperino.warning.thin_competitors";
            case "LOW_LIQUIDITY" -> "flipperino.warning.low_liquidity";
            default -> "flipperino.warning.unknown";
        };
    }

    /** Age of the valuation that produced this opportunity, or -1 when the timestamp is unknown. */
    public static long dataAgeSeconds(Opportunity opportunity, Instant now) {
        return Timestamps.ageSeconds(opportunity.updatedAt(), now);
    }

    public static boolean isStale(Opportunity opportunity, Instant now) {
        return Timestamps.isStale(opportunity.updatedAt(), now, STALE_AFTER_SECONDS);
    }

    private static long net(long price) {
        return price - TradeFees.binListingFee(price) - TradeFees.collectionTax(price);
    }
}
