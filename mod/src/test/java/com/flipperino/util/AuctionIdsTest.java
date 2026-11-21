package com.flipperino.util;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AuctionIdsTest {
    @Test
    void acceptsHypixelAndBackendIds() {
        assertTrue(AuctionIds.isValid("11111111-1111-4111-8111-111111111111"));
        assertTrue(AuctionIds.isValid("opp_01J8Z3K4"));
        assertTrue(AuctionIds.isValid("a"));
    }

    @Test
    void rejectsValuesThatCouldBreakOutOfACommand() {
        assertFalse(AuctionIds.isValid(null));
        assertFalse(AuctionIds.isValid(""));
        assertFalse(AuctionIds.isValid("   "));
        assertFalse(AuctionIds.isValid("abc def"));
        assertFalse(AuctionIds.isValid("abc\n/op attacker"));
        assertFalse(AuctionIds.isValid("abc/../def"));
        assertFalse(AuctionIds.isValid("abc\u0000"));
        assertFalse(AuctionIds.isValid("a".repeat(AuctionIds.MAX_LENGTH + 1)));
    }
}
