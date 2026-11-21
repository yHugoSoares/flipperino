package com.flipperino.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class CoinsTest {
    @Test
    void parsesPlainAmounts() {
        assertEquals(1_234L, Coins.parse("1,234"));
        assertEquals(0L, Coins.parse("0"));
    }

    @Test
    void parsesSuffixedAmounts() {
        assertEquals(1_200L, Coins.parse("1.2k"));
        assertEquals(3_500_000L, Coins.parse("3.5M"));
        assertEquals(2_000_000_000L, Coins.parse("2b"));
        assertEquals(1_500_000_000_000L, Coins.parse("1.5t"));
    }

    @Test
    void roundsToWholeCoins() {
        assertEquals(1_235L, Coins.parse("1.2345k"));
    }

    @Test
    void rejectsMalformedAmounts() {
        assertThrows(IllegalArgumentException.class, () -> Coins.parse(""));
        assertThrows(IllegalArgumentException.class, () -> Coins.parse("abc"));
        assertThrows(IllegalArgumentException.class, () -> Coins.parse("1.2x"));
        assertThrows(IllegalArgumentException.class, () -> Coins.parse("-5"));
        assertThrows(IllegalArgumentException.class, () -> Coins.parse(null));
    }

    @Test
    void formatsWithGrouping() {
        assertEquals("1,234,567", Coins.format(1_234_567L));
        assertEquals("0", Coins.format(0L));
        assertThrows(IllegalArgumentException.class, () -> Coins.format(-1L));
    }

    @Test
    void compactsLargeAmountsForChat() {
        assertEquals("999", Coins.compact(999L));
        assertEquals("1.0k", Coins.compact(1_000L));
        assertEquals("4.2M", Coins.compact(4_200_000L));
        assertEquals("255M", Coins.compact(255_000_000L));
        assertEquals("1.0B", Coins.compact(1_000_000_000L));
        assertEquals("1.5T", Coins.compact(1_500_000_000_000L));
        assertThrows(IllegalArgumentException.class, () -> Coins.compact(-1L));
    }
}
