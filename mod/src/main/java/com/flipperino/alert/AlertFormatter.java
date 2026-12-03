package com.flipperino.alert;

import com.flipperino.config.FlipFilters;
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

    /** Filter-aware line used by the live chat path and /flipperino list. */
    public static String format(Opportunity opportunity, Instant now, FlipFilters filters) {
        String name = opportunity.item().name();
        if (name == null || name.isBlank()) {
            name = opportunity.item().itemId();
        }
        if (name.length() > 48) {
            name = name.substring(0, 45) + "...";
        }

        String buy = amount(opportunity.buyPrice(), filters);
        String sell = amount(opportunity.resale().median(), filters);
        String profit = (opportunity.netProfit() >= 0 ? "+" : "-")
                + amount(Math.abs(opportunity.netProfit()), filters);
        String percent = String.format(Locale.ROOT, "%d%%",
                Math.round(opportunity.margin() * 100.0));
        String countdown = filters.mod.countdown
                ? " | " + remaining(opportunity.endsAtInstant(), now)
                : "";
        String seller = filters.visibility.seller && !opportunity.sellerUuid().isBlank()
                ? " | seller " + opportunity.sellerUuid()
                : "";
        String volume = filters.visibility.volume
                ? " | vol " + opportunity.volume()
                : "";
        String slbin = filters.visibility.slbin && opportunity.secondLowestBin() > 0
                ? " | next " + amount(opportunity.secondLowestBin(), filters)
                : "";
        String med = filters.visibility.medPrice
                ? " | med " + amount(opportunity.medianPrice(), filters)
                : "";

        if (filters.mod.format != null && !filters.mod.format.isBlank()) {
            return filters.mod.format
                    .replace("{item}", name)
                    .replace("{cost}", buy)
                    .replace("{profit}", profit)
                    .replace("{percent}", percent)
                    .replace("{confidence}", opportunity.confidence())
                    .replace("{lbin}", buy)
                    .replace("{slbin}", amount(opportunity.secondLowestBin(), filters))
                    .replace("{med}", amount(opportunity.medianPrice(), filters))
                    .replace("{volume}", Integer.toString(opportunity.volume()))
                    .replace("{seller}", opportunity.sellerUuid())
                    .replace("{ends}", remaining(opportunity.endsAtInstant(), now));
        }

        StringBuilder text = new StringBuilder(name);
        if (filters.visibility.cost) {
            text.append(" | buy ").append(buy);
        }
        if (filters.visibility.estProfit) {
            text.append(" | ").append(profit);
            if (filters.visibility.profitPercent) {
                text.append(" (").append(percent).append(')');
            }
            text.append(" | sell ~").append(sell);
        }
        text.append(" | ").append(opportunity.confidence());
        text.append(slbin).append(med).append(volume).append(seller).append(countdown);
        if (!opportunity.riskFlags().isEmpty()) {
            text.append(" | !").append(String.join(",", opportunity.riskFlags()));
        }
        return text.toString();
    }

    private static String amount(long coins, FlipFilters filters) {
        return filters.mod.shortNumbers ? Coins.compact(coins) : Coins.format(coins);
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
