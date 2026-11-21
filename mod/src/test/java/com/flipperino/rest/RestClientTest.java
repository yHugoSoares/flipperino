package com.flipperino.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.flipperino.config.FlipperinoConfig;
import com.flipperino.feed.Opportunity;
import java.util.List;
import org.junit.jupiter.api.Test;

class RestClientTest {
    @Test
    void derivesHttpBaseFromTheWebSocketUrl() {
        FlipperinoConfig config = FlipperinoConfig.defaults();
        assertEquals("http://127.0.0.1:8000", RestClient.baseUrl(config));

        config.serverUrl = "ws://127.0.0.1:8080/ws/opportunities";
        assertEquals("http://127.0.0.1:8080", RestClient.baseUrl(config));

        config.serverUrl = "wss://flipperino.example/ws/opportunities";
        assertEquals("https://flipperino.example", RestClient.baseUrl(config));
    }

    @Test
    void parsesAnExplanationResponse() {
        String json = """
                {
                  "auctionId": "auction-1",
                  "itemId": "HYPERION",
                  "featureHash": "9f2c4a7d1e5b8c30",
                  "buyPrice": 4200000,
                  "fees": { "listing": 56000, "collection": 56000, "total": 112000 },
                  "resale": { "low": 5100000, "median": 5600000, "high": 6100000 },
                  "comparables": { "count": 20, "windowHours": 168, "recencyWeighted": true },
                  "confidence": "high",
                  "warnings": ["WEAK_COMPARABLES"],
                  "reasoning": ["20 comparable sales"],
                  "modelVersion": "valuation-v1",
                  "computedAt": "2026-11-21T12:00:00+00:00"
                }
                """;

        ValuationExplanation explanation = RestClient.parseExplanation(json);

        assertEquals("auction-1", explanation.auctionId());
        assertEquals(5_600_000L, explanation.resale().median());
        assertEquals(112_000L, explanation.fees().total());
        assertEquals(20, explanation.comparables().count());
        assertTrue(explanation.comparables().recencyWeighted());
        assertEquals(List.of("WEAK_COMPARABLES"), explanation.warnings());
        assertEquals("valuation-v1", explanation.modelVersion());
    }

    @Test
    void rejectsAnIncompleteExplanation() {
        assertThrows(IllegalArgumentException.class, () -> RestClient.parseExplanation("{}"));
    }

    @Test
    void parsesAnOpportunityArray() {
        String json = """
                [{
                  "id": "opp_1",
                  "auctionId": "auction-1",
                  "item": {
                    "itemId": "HYPERION",
                    "name": "Heroic Hyperion",
                    "tier": "MYTHIC",
                    "category": "DUNGEON_WEAPON",
                    "featureHash": "9f2c4a7d1e5b8c30"
                  },
                  "buyPrice": 4200000,
                  "resale": { "low": 5100000, "median": 5600000, "high": 6100000 },
                  "netProfit": 1305000,
                  "margin": 0.311,
                  "confidence": "high",
                  "expectedHoldHours": 18.5,
                  "riskFlags": [],
                  "endsAt": "2026-11-21T18:45:00+00:00",
                  "updatedAt": "2026-11-21T12:00:00+00:00"
                }]
                """;

        List<Opportunity> opportunities = RestClient.parseOpportunities(json);

        assertEquals(1, opportunities.size());
        assertEquals("HYPERION", opportunities.getFirst().item().itemId());
    }
}
