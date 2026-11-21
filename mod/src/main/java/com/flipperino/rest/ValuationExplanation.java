package com.flipperino.rest;

import java.util.List;

/** Parsed /valuations/{auction_id} response. */
public record ValuationExplanation(
        String auctionId,
        String itemId,
        String featureHash,
        long buyPrice,
        Fees fees,
        Resale resale,
        Comparables comparables,
        String confidence,
        List<String> warnings,
        List<String> reasoning,
        String modelVersion,
        String computedAt) {

    public ValuationExplanation {
        warnings = warnings == null ? List.of() : List.copyOf(warnings);
        reasoning = reasoning == null ? List.of() : List.copyOf(reasoning);
    }

    public record Fees(long listing, long collection, long total) {
    }

    public record Resale(long low, long median, long high) {
    }

    public record Comparables(int count, int windowHours, boolean recencyWeighted) {
    }
}
