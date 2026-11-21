package com.flipperino.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

/**
 * Parses and formats SkyBlock coin amounts.
 *
 * <p>SkyBlock displays large values with {@code k}, {@code m}, {@code b}, and {@code t} suffixes,
 * often with thousands separators. This helper is intentionally strict: malformed input throws
 * instead of guessing, so a bad lore line can never silently become a wrong price.
 */
public final class Coins {
    private static final BigDecimal THOUSAND = BigDecimal.valueOf(1_000L);

    private Coins() {
    }

    public static long parse(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("coin amount is null");
        }

        String normalized = raw.trim()
                .toLowerCase(Locale.ROOT)
                .replace(",", "")
                .replace(" ", "");
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("coin amount is empty");
        }

        BigDecimal multiplier = BigDecimal.ONE;
        char suffix = normalized.charAt(normalized.length() - 1);
        if (Character.isLetter(suffix)) {
            multiplier = switch (suffix) {
                case 'k' -> THOUSAND;
                case 'm' -> THOUSAND.pow(2);
                case 'b' -> THOUSAND.pow(3);
                case 't' -> THOUSAND.pow(4);
                default -> throw new IllegalArgumentException("unknown coin suffix: " + suffix);
            };
            normalized = normalized.substring(0, normalized.length() - 1);
        }

        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("coin amount has a suffix but no value");
        }

        BigDecimal value;
        try {
            value = new BigDecimal(normalized);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("invalid coin amount: " + raw, exception);
        }

        if (value.signum() < 0) {
            throw new IllegalArgumentException("coin amount must not be negative: " + raw);
        }

        return value.multiply(multiplier)
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact();
    }

    public static String format(long coins) {
        if (coins < 0) {
            throw new IllegalArgumentException("coin amount must not be negative: " + coins);
        }
        return String.format(Locale.ROOT, "%,d", coins);
    }

    public static String compact(long coins) {
        if (coins < 0) {
            throw new IllegalArgumentException("coin amount must not be negative: " + coins);
        }
        if (coins < 1_000L) {
            return Long.toString(coins);
        }

        String[] units = {"k", "M", "B", "T"};
        double value = coins;
        int unit = -1;
        while (value >= 1_000.0 && unit < units.length - 1) {
            value /= 1_000.0;
            unit++;
        }
        if (value >= 100.0) {
            return String.format(Locale.ROOT, "%.0f%s", value, units[unit]);
        }
        return String.format(Locale.ROOT, "%.1f%s", value, units[unit]);
    }
}
