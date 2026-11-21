package com.flipperino.journal;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class TradeFeesTest {
    @Test
    void binListingFeeTiersMatchTheBackend() {
        assertEquals(0L, TradeFees.binListingFee(0));
        assertEquals(10_000L, TradeFees.binListingFee(1_000_000));
        assertEquals(99_999L, TradeFees.binListingFee(9_999_999));
        assertEquals(200_000L, TradeFees.binListingFee(10_000_000));
        assertEquals(2_000_000L, TradeFees.binListingFee(100_000_000));
        assertEquals(2_500_000L, TradeFees.binListingFee(100_000_001));
    }

    @Test
    void collectionTaxStartsAboveOneMillionAndIsCapped() {
        assertEquals(0L, TradeFees.collectionTax(1_000_000));
        assertEquals(1L, TradeFees.collectionTax(1_000_001));
        assertEquals(5_000L, TradeFees.collectionTax(1_005_000));
        assertEquals(20_000L, TradeFees.collectionTax(2_000_000));
    }

    @Test
    void netSubtractsBothFees() {
        assertEquals(5_488_000L, TradeFees.net(5_600_000));
        assertEquals(0L, TradeFees.net(0));
    }
}
