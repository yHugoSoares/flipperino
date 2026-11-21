package com.flipperino.market;

/** Canonical, price-relevant features for one standalone item. */
public record LocalFeatures(
        String itemId,
        String category,
        String tier,
        String featureHash,
        String marketKey) {
}
