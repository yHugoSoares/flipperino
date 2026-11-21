package com.flipperino.market;

import java.time.Instant;

/** One locally observed sold BIN auction. */
public record LocalSale(
        String auctionId,
        String itemId,
        String marketKey,
        String featureHash,
        String itemName,
        String tier,
        String category,
        long price,
        long soldAtEpochMillis) {

    public Instant soldAt() {
        return Instant.ofEpochMilli(soldAtEpochMillis);
    }
}
