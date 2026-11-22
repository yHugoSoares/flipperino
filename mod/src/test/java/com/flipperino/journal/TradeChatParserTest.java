package com.flipperino.journal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class TradeChatParserTest {
    @Test
    void parsesPurchases() {
        TradeChatParser.Trade trade = TradeChatParser.parse(
                "You purchased Jaded Helmet of Divan for 18,900,000 coins!");

        var purchase = assertInstanceOf(TradeChatParser.Purchase.class, trade);
        assertEquals("Jaded Helmet of Divan", purchase.itemName());
        assertEquals(18_900_000L, purchase.price());
    }

    @Test
    void parsesBothSaleForms() {
        var sold = assertInstanceOf(TradeChatParser.Sale.class,
                TradeChatParser.parse("You sold Wolf Talisman for 5,300,000 coins!"));
        assertEquals(5_300_000L, sold.price());

        var auction = assertInstanceOf(TradeChatParser.Sale.class,
                TradeChatParser.parse("Your auction of Wolf Talisman sold for 5.3M coins!"));
        assertEquals(5_300_000L, auction.price());
    }

    @Test
    void parsesAuctionWins() {
        var won = assertInstanceOf(TradeChatParser.Purchase.class,
                TradeChatParser.parse(
                        "[Auction] You won the auction for Aspect of the End with a bid of 441,043 coins!"));
        assertEquals("Aspect of the End", won.itemName());
        assertEquals(441_043L, won.price());
    }

    @Test
    void ignoresUnrelatedChat() {
        assertNull(TradeChatParser.parse("Guild > Steve: hello"));
        assertNull(TradeChatParser.parse("You earned 12,000 coins from the auction!"));
        assertNull(TradeChatParser.parse(null));
    }

    @Test
    void normalizesNames() {
        assertEquals("heroic hyperion", TradeChatParser.normalizeItemName("§6Heroic Hyperion ✪✪✪✪✪"));
        assertEquals("wolf talisman", TradeChatParser.normalizeItemName("Wolf Talisman"));
    }
}
