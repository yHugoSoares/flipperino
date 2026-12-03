package com.flipperino.alert;

import com.flipperino.config.FlipFilters;
import com.flipperino.config.FlipperinoConfig;
import com.flipperino.feed.Opportunity;
import com.flipperino.market.OpportunityFilter;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Decides whether an opportunity should produce a chat alert. Pure and deterministic for tests.
 *
 * <p>Snapshots prime the seen set without alerting, so a reconnect does not replay every listing.
 * Filter/cooldown rejections are not marked seen, so a later change can still alert once.
 */
public final class AlertPolicy {
    private static final Duration SEEN_TTL = Duration.ofMinutes(30);
    private static final Duration RATE_WINDOW = Duration.ofMinutes(1);

    private final Map<String, Instant> seen = new HashMap<>();
    private final Deque<Instant> recentAlerts = new ArrayDeque<>();
    private Instant lastAlert = Instant.EPOCH;

    public void primeSnapshot(List<Opportunity> opportunities, Instant now) {
        pruneSeen(now);
        for (Opportunity opportunity : opportunities) {
            if (opportunity != null && opportunity.id() != null) {
                seen.put(opportunity.id(), now);
            }
        }
    }

    public boolean allow(Opportunity opportunity, FlipperinoConfig config, Instant now) {
        return allow(opportunity, config, FlipFilters.fromConfig(config), now);
    }

    public boolean allow(
            Opportunity opportunity,
            FlipperinoConfig config,
            FlipFilters filters,
            Instant now) {
        if (opportunity == null || !opportunity.isValid()) {
            return false;
        }
        if (filters.mod.blockTenSecMsg
                && opportunity.endsAtInstant() != null
                && Duration.between(now, opportunity.endsAtInstant()).getSeconds() < 10) {
            return false;
        }
        pruneSeen(now);

        String id = opportunity.id();
        if (seen.containsKey(id)) {
            return false;
        }
        if (!config.alertsEnabled || config.doNotDisturb) {
            // DND is explicit: do not queue a backlog for later.
            seen.put(id, now);
            return false;
        }
        if (!matches(opportunity, config, filters)) {
            return false;
        }

        while (!recentAlerts.isEmpty()
                && Duration.between(recentAlerts.peekFirst(), now).compareTo(RATE_WINDOW) >= 0) {
            recentAlerts.removeFirst();
        }
        if (recentAlerts.size() >= config.maxAlertsPerMinute) {
            return false;
        }
        if (!lastAlert.equals(Instant.EPOCH)
                && Duration.between(lastAlert, now).getSeconds() < config.alertCooldownSeconds) {
            return false;
        }

        seen.put(id, now);
        lastAlert = now;
        recentAlerts.addLast(now);
        return true;
    }

    public boolean matches(Opportunity opportunity, FlipperinoConfig config) {
        return OpportunityFilter.matches(opportunity, config);
    }

    public boolean matches(
            Opportunity opportunity,
            FlipperinoConfig config,
            FlipFilters filters) {
        return OpportunityFilter.matches(opportunity, config, filters);
    }

    public int seenCount() {
        return seen.size();
    }

    private void pruneSeen(Instant now) {
        seen.entrySet().removeIf(entry -> Duration.between(entry.getValue(), now).compareTo(SEEN_TTL) > 0);
    }
}
