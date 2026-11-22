package com.flipperino.alert;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.flipperino.config.FlipperinoConfig;
import com.flipperino.feed.FeedStatus;
import com.flipperino.feed.Opportunity;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

class AlertManagerTest {
    private static final Instant NOW = Instant.parse("2026-11-21T12:00:00Z");

    private static Opportunity opportunity(String updatedAt) {
        return new Opportunity(
                "local-a",
                "auction-a",
                new Opportunity.ItemInfo(
                        "HYPERION", "Heroic Hyperion", "MYTHIC", "DUNGEON_WEAPON", "hash"),
                10_000_000L,
                new Opportunity.Resale(11_000_000L, 12_000_000L, 13_000_000L),
                1_640_000L,
                0.164,
                "high",
                12.0,
                List.of(),
                "2026-11-21T13:00:00Z",
                updatedAt);
    }

    private static AlertManager manager(CountingSink sink) {
        FlipperinoConfig config = FlipperinoConfig.defaults();
        return new AlertManager(
                () -> config,
                sink,
                new AlertPolicy(),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void alertsWhenConnectedAndFresh() {
        CountingSink sink = new CountingSink();
        AlertManager manager = manager(sink);
        manager.onStatus(FeedStatus.CONNECTED);

        manager.onOpportunity(opportunity("2026-11-21T11:59:30Z"));

        assertEquals(1, sink.alerts);
    }

    @Test
    void suppressesAlertsWhileDisconnected() {
        CountingSink sink = new CountingSink();
        AlertManager manager = manager(sink);
        manager.onStatus(FeedStatus.DISCONNECTED);

        manager.onOpportunity(opportunity("2026-11-21T11:59:30Z"));

        assertEquals(0, sink.alerts);
    }

    @Test
    void suppressesAlertsForStaleSnapshots() {
        CountingSink sink = new CountingSink();
        AlertManager manager = manager(sink);
        manager.onStatus(FeedStatus.CONNECTED);

        manager.onOpportunity(opportunity("2026-11-21T11:50:00Z"));

        assertEquals(0, sink.alerts);
    }

    @Test
    void reconnectSnapshotPrimesWithoutAlerting() {
        CountingSink sink = new CountingSink();
        AlertManager manager = manager(sink);
        manager.onStatus(FeedStatus.CONNECTED);
        manager.onStatus(FeedStatus.DISCONNECTED);
        manager.onStatus(FeedStatus.CONNECTED);

        manager.onSnapshot(List.of(opportunity("2026-11-21T11:59:30Z")));

        assertEquals(0, sink.alerts);
    }

    @Test
    void allowsAlertsBeforeTheFirstStatusEvent() {
        CountingSink sink = new CountingSink();
        AlertManager manager = manager(sink);

        manager.onOpportunity(opportunity("2026-11-21T11:59:30Z"));

        assertEquals(1, sink.alerts);
    }

    private static final class CountingSink implements AlertSink {
        private int alerts;

        @Override
        public void chatAlert(Opportunity opportunity, String text) {
            alerts++;
        }

        @Override
        public void playPing() {
        }

        @Override
        public void statusChanged(FeedStatus status) {
        }
    }
}
