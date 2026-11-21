package com.flipperino.alert;

import com.flipperino.feed.Opportunity;
import com.flipperino.util.Coins;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

/** Human-readable chat line. The clickable command is attached by the UI sink. */
public final class AlertFormatter {
    private AlertFormatter() {
    }

    public static String format(Opportunity opportunity, Instant now) {
        String name = opportunity.item().name();
        if (name == null || name.isBlank()) {
            name = opportunity.item().itemId();
        }
        if (name.length() > 48) {
            name = name.substring(0, 45) + "...";
        }

        String profit = (opportunity.netProfit() >= 0 ? "+" : "-")
                + Coins.compact(Math.abs(opportunity.netProfit()));
        String percent = String.format(Locale.ROOT, "%d%%", Math.round(opportunity.margin() * 100.0));
        String flags = opportunity.riskFlags().isEmpty()
                ? ""
                : " | !" + String.join(",", opportunity.riskFlags());

        return String.format(
                Locale.ROOT,
                "%s | buy %s | sell ~%s | %s (%s) | %s | %s%s",
                name,
                Coins.compact(opportunity.buyPrice()),
                Coins.compact(opportunity.resale().median()),
                profit,
                percent,
                opportunity.confidence(),
                remaining(opportunity.endsAtInstant(), now),
                flags);
    }

    public static String remaining(Instant endsAt, Instant now) {
        if (endsAt == null) {
            return "?";
        }
        long seconds = Duration.between(now, endsAt).getSeconds();
        if (seconds <= 0) {
            return "ending";
        }
        if (seconds < 60) {
            return "<1m";
        }
        long minutes = seconds / 60;
        if (minutes < 60) {
            return minutes + "m";
        }
        long hours = minutes / 60;
        if (hours < 24) {
            return hours + "h";
        }
        return (hours / 24) + "d";
    }
}
