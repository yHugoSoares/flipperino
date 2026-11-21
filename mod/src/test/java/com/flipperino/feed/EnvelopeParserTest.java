package com.flipperino.feed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class EnvelopeParserTest {
    private static final String OPPORTUNITY = """
            {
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
              "riskFlags": ["WEAK_COMPARABLES"],
              "endsAt": "2026-11-21T18:45:00+00:00",
              "updatedAt": "2026-11-21T12:00:00+00:00"
            }
            """;

    @Test
    void parsesSnapshotWithOpportunities() {
        EnvelopeParser.Envelope envelope = EnvelopeParser.parse("""
                { "type": "snapshot", "ts": "2026-11-21T12:00:00+00:00", "sequence": 7,
                  "payload": { "opportunities": [%s], "count": 1 } }
                """.formatted(OPPORTUNITY));

        assertEquals("snapshot", envelope.type());
        assertEquals(7, envelope.sequence());

        List<Opportunity> opportunities = EnvelopeParser.parseSnapshot(envelope.payload());
        assertEquals(1, opportunities.size());
        Opportunity opportunity = opportunities.getFirst();
        assertEquals("HYPERION", opportunity.item().itemId());
        assertEquals(5_600_000L, opportunity.resale().median());
        assertEquals(List.of("WEAK_COMPARABLES"), opportunity.riskFlags());
        assertEquals(Instant.parse("2026-11-21T18:45:00Z"), opportunity.endsAtInstant());
    }

    @Test
    void parsesOpportunityFrame() {
        EnvelopeParser.Envelope envelope = EnvelopeParser.parse("""
                { "type": "opportunity", "sequence": 8, "payload": %s }
                """.formatted(OPPORTUNITY));

        Opportunity opportunity = EnvelopeParser.parseOpportunity(envelope.payload());

        assertEquals("auction-1", opportunity.auctionId());
        assertEquals(1_305_000L, opportunity.netProfit());
        assertTrue(opportunity.isValid());
    }

    @Test
    void rejectsAuctionIdsThatCouldBeInjectedIntoACommand() {
        String malicious = OPPORTUNITY.replace(
                "\"auctionId\": \"auction-1\"",
                "\"auctionId\": \"auction-1 /op attacker\"");

        EnvelopeParser.Envelope envelope = EnvelopeParser.parse("""
                { "type": "opportunity", "sequence": 8, "payload": %s }
                """.formatted(malicious));

        assertThrows(
                EnvelopeParser.FeedParseException.class,
                () -> EnvelopeParser.parseOpportunity(envelope.payload()));
    }

    @Test
    void unknownFrameTypesAreAcceptedForForwardCompatibility() {
        EnvelopeParser.Envelope envelope = EnvelopeParser.parse("""
                { "type": "future-frame", "payload": {} }
                """);

        assertEquals("future-frame", envelope.type());
        assertEquals(0, envelope.sequence());
    }

    @Test
    void rejectsMalformedJsonAndMissingTypes() {
        assertThrows(EnvelopeParser.FeedParseException.class, () -> EnvelopeParser.parse("{"));
        assertThrows(EnvelopeParser.FeedParseException.class, () -> EnvelopeParser.parse("{}"));
    }

    @Test
    void snapshotSkipsMalformedEntries() {
        EnvelopeParser.Envelope envelope = EnvelopeParser.parse("""
                { "type": "snapshot",
                  "payload": { "opportunities": [%s, {"id": "broken"}] } }
                """.formatted(OPPORTUNITY));

        assertEquals(1, EnvelopeParser.parseSnapshot(envelope.payload()).size());
    }
}
