package com.flipperino.alert;

import com.flipperino.config.FlipFilters;
import com.flipperino.config.FlipperinoConfig;
import com.flipperino.feed.FeedStatus;
import com.flipperino.feed.Opportunity;
import com.flipperino.util.Timestamps;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.function.Supplier;

/** Bridges feed events to the alert policy and UI sink. */
public final class AlertManager {
    private final Supplier<FlipperinoConfig> config;
    private final Supplier<FlipFilters> filters;
    private final AlertSink sink;
    private final AlertPolicy policy;
    private final Clock clock;
    private FeedStatus lastStatus = FeedStatus.STOPPED;
    private FeedStatus status = FeedStatus.STOPPED;
    private boolean statusKnown;
    private boolean primed;
    /** Data older than this is not alertable; the UI shows the stale banner instead. */
    private static final long MAX_DATA_AGE_SECONDS = 180L;

    public AlertManager(Supplier<FlipperinoConfig> config, AlertSink sink) {
        this(config, () -> FlipFilters.defaults(), sink, new AlertPolicy(), Clock.systemUTC());
    }

    public AlertManager(
            Supplier<FlipperinoConfig> config,
            Supplier<FlipFilters> filters,
            AlertSink sink) {
        this(config, filters, sink, new AlertPolicy(), Clock.systemUTC());
    }

    public AlertManager(
            Supplier<FlipperinoConfig> config,
            AlertSink sink,
            AlertPolicy policy,
            Clock clock) {
        this(config, () -> FlipFilters.defaults(), sink, policy, clock);
    }

    public AlertManager(
            Supplier<FlipperinoConfig> config,
            Supplier<FlipFilters> filters,
            AlertSink sink,
            AlertPolicy policy,
            Clock clock) {
        this.config = config;
        this.filters = filters;
        this.sink = sink;
        this.policy = policy;
        this.clock = clock;
    }

    public void onStatus(FeedStatus status) {
        if (status == lastStatus) {
            return;
        }
        lastStatus = status;
        this.status = status;
        statusKnown = true;
        if (status != FeedStatus.CONNECTED) {
            // Reconnects re-send full snapshots; re-prime so those do not replay as alerts.
            primed = false;
        }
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
        Instant now = Instant.now(clock);
        if (statusKnown && status != FeedStatus.CONNECTED) {
            // Offline or reconnecting: do not alert on data the player cannot trust.
            return;
        }
        if (opportunity == null
                || Timestamps.isStale(
                        opportunity.updatedAt(), now, MAX_DATA_AGE_SECONDS)) {
            return;
        }
        FlipperinoConfig settings = config.get();
        FlipFilters activeFilters = filters.get();
        if (!policy.allow(opportunity, settings, activeFilters, now)) {
            return;
        }
        sink.chatAlert(opportunity, AlertFormatter.format(opportunity, now, activeFilters));
        if (settings.alertSound && activeFilters.mod.soundOnFlip) {
            sink.playPing();
        }
    }
}
