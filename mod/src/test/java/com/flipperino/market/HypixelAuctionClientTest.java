package com.flipperino.market;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class HypixelAuctionClientTest {
    @Test
    void parsesBinPagesAndSkipsAuctionsAndBids() {
        String json = """
                {
                  "success": true,
                  "page": 0,
                  "totalPages": 3,
                  "auctions": [
                    {
                      "_id": "bin-1",
                      "item_name": "Heroic Hyperion",
                      "tier": "MYTHIC",
                      "category": "weapon",
                      "starting_bid": 4200000,
                      "bin": true,
                      "end": 1765000000000,
                      "item_bytes": "abc"
                    },
                    {
                      "_id": "bid-1",
                      "item_name": "Auction item",
                      "tier": "RARE",
                      "category": "weapon",
                      "starting_bid": 100,
                      "bin": false,
                      "end": 1765000000000
                    }
                  ]
                }
                """;

        HypixelAuctionClient.Page page = HypixelAuctionClient.parsePage(json);

        assertEquals(0, page.page());
        assertEquals(3, page.totalPages());
        assertEquals(1, page.auctions().size());
        assertEquals("bin-1", page.auctions().getFirst().auctionId());
        assertEquals(4_200_000L, page.auctions().getFirst().startingBid());
    }

    @Test
    void parsesEndedAuctionIds() {
        String json = """
                {
                  "success": true,
                  "auctions": [
                    { "auction_id": "ended-1", "price": 100, "bin": true },
                    { "auction_id": "ended-2", "price": 200, "bin": false }
                  ]
                }
                """;

        assertEquals(
                java.util.Set.of("ended-1", "ended-2"),
                HypixelAuctionClient.parseEnded(json).stream()
                        .map(HypixelAuctionClient.EndedAuction::auctionId)
                        .collect(java.util.stream.Collectors.toSet()));
    }
}
