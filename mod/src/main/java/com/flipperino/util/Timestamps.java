package com.flipperino.util;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;

/** Parsing and age helpers for ISO-8601 timestamps received from the feed. */
public final class Timestamps {
    private Timestamps() {
    }

    public static Instant parse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return OffsetDateTime.parse(value).toInstant();
        } catch (DateTimeParseException first) {
            try {
                return Instant.parse(value);
            } catch (DateTimeParseException second) {
                return null;
            }
        }
    }

    /** Seconds since {@code value}, or -1 when it cannot be parsed. */
    public static long ageSeconds(String value, Instant now) {
        Instant instant = parse(value);
        if (instant == null) {
            return -1L;
        }
        return Math.max(0L, Duration.between(instant, now).getSeconds());
    }

    public static boolean isStale(String value, Instant now, long maxAgeSeconds) {
        long age = ageSeconds(value, now);
        return age >= 0 && age > maxAgeSeconds;
    }
}
