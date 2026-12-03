package com.flipperino.market;

import java.time.Instant;

/** One active BIN listing after NBT parsing. */
public record LocalItem(
        String auctionId,
        String itemName,
        String tier,
        String category,
        String itemId,
        String featureHash,
        String marketKey,
        long buyPrice,
        Instant endsAt,
        String sellerUuid) {

    public LocalItem {
        sellerUuid = sellerUuid == null ? "" : sellerUuid;
    }

    public LocalItem(
            String auctionId,
            String itemName,
            String tier,
            String category,
            String itemId,
            String featureHash,
            String marketKey,
            long buyPrice,
            Instant endsAt) {
        this(auctionId, itemName, tier, category, itemId, featureHash, marketKey, buyPrice,
                endsAt, "");
    }
}
