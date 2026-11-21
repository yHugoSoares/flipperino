package com.flipperino.alert;

import com.flipperino.config.FlipperinoConfig;
import com.flipperino.feed.Opportunity;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Decides whether an opportunity should produce a chat alert. Pure and deterministic for tests.
 *
 * <p>Snapshots prime the seen set without alerting, so a reconnect does not replay every listing.
 * Filter/cooldown rejections are not marked seen, so a later change can still alert once.
 */
public final class AlertPolicy {
    private static final Duration SEEN_TTL = Duration.ofMinutes(30);
    private static final Duration RATE_WINDOW = Duration.ofMinutes(1);
    private static final Map<String, Integer> CONFIDENCE_RANK = Map.of("low", 0, "med", 1, "high", 2);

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
        if (opportunity == null || !opportunity.isValid()) {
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
        if (!matches(opportunity, config)) {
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
        if (opportunity.netProfit() < config.minProfit) {
            return false;
        }
        if (opportunity.margin() < config.minMargin) {
            return false;
        }
        int minimum = CONFIDENCE_RANK.getOrDefault(config.minConfidence, 1);
        int actual = CONFIDENCE_RANK.getOrDefault(opportunity.confidence(), 0);
        if (actual < minimum) {
            return false;
        }

        long cap = config.effectivePriceCap();
        if (cap > 0 && opportunity.buyPrice() > cap) {
            return false;
        }

        String itemId = opportunity.item().itemId().toUpperCase(java.util.Locale.ROOT);
        Set<String> blacklist = Set.copyOf(config.blacklist);
        Set<String> whitelist = Set.copyOf(config.whitelist);
        if (blacklist.contains(itemId)) {
            return false;
        }
        if (!whitelist.isEmpty() && !whitelist.contains(itemId)) {
            return false;
        }
        return config.categories.isEmpty()
                || config.categories.contains(opportunity.item().category());
    }

    public int seenCount() {
        return seen.size();
    }

    private void pruneSeen(Instant now) {
        seen.entrySet().removeIf(entry -> Duration.between(entry.getValue(), now).compareTo(SEEN_TTL) > 0);
    }
}
