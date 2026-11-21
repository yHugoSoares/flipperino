package com.flipperino.util;

import java.util.regex.Pattern;

/**
 * Validates auction ids at every trust boundary.
 *
 * <p>Auction ids end up inside clickable chat commands and client commands. Hypixel ids are UUIDs,
 * but anything received from the network or read back from a local JSON file is untrusted input:
 * spaces, newlines, slashes, or an over-long value must never reach a command string.
 */
public final class AuctionIds {
    /** Longest id accepted; Hypixel UUIDs are 36 characters with dashes. */
    public static final int MAX_LENGTH = 64;
    private static final Pattern SAFE = Pattern.compile("[A-Za-z0-9_-]+");

    private AuctionIds() {
    }

    public static boolean isValid(String auctionId) {
        return auctionId != null
                && !auctionId.isBlank()
                && auctionId.length() <= MAX_LENGTH
                && SAFE.matcher(auctionId).matches();
    }
}
