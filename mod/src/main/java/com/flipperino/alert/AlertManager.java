package com.flipperino.alert;

import com.flipperino.config.FlipperinoConfig;
import com.flipperino.feed.FeedStatus;
import com.flipperino.feed.Opportunity;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.function.Supplier;

/** Bridges feed events to the alert policy and UI sink. */
public final class AlertManager {
    private final Supplier<FlipperinoConfig> config;
    private final AlertSink sink;
    private final AlertPolicy policy;
    private final Clock clock;
    private FeedStatus lastStatus = FeedStatus.STOPPED;
    private boolean primed;

    public AlertManager(Supplier<FlipperinoConfig> config, AlertSink sink) {
        this(config, sink, new AlertPolicy(), Clock.systemUTC());
    }

    public AlertManager(
            Supplier<FlipperinoConfig> config,
            AlertSink sink,
            AlertPolicy policy,
            Clock clock) {
        this.config = config;
        this.sink = sink;
        this.policy = policy;
        this.clock = clock;
    }

    public void onStatus(FeedStatus status) {
        if (status == lastStatus) {
            return;
        }
        lastStatus = status;
        sink.statusChanged(status);
    }

    public void onSnapshot(List<Opportunity> opportunities) {
        Instant now = Instant.now(clock);
        if (!primed) {
            policy.primeSnapshot(opportunities, now);
            primed = true;
            return;
        }
        // Local scans and reconnects can deliver a full snapshot. Alert only newly seen ids,
        // then mark the rest as seen so the next snapshot stays quiet.
        for (Opportunity opportunity : opportunities) {
            onOpportunity(opportunity);
        }
        policy.primeSnapshot(opportunities, now);
    }

    public void onOpportunity(Opportunity opportunity) {
        FlipperinoConfig settings = config.get();
        if (!policy.allow(opportunity, settings, Instant.now(clock))) {
            return;
        }
        sink.chatAlert(opportunity, AlertFormatter.format(opportunity, Instant.now(clock)));
        if (settings.alertSound) {
            sink.playPing();
        }
    }
}
