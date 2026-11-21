package com.flipperino.feed;

import com.flipperino.config.FlipperinoConfig;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

/** Builds the filtered WebSocket URL. Pure and unit-tested. */
public final class FeedUrl {
    private static final int LIMIT = 100;

    private FeedUrl() {
    }

    public static String build(FlipperinoConfig config) {
        String query = query(config);
        if (query.isEmpty()) {
            return config.serverUrl;
        }
        char separator = config.serverUrl.contains("?") ? '&' : '?';
        return config.serverUrl + separator + query;
    }

    public static String query(FlipperinoConfig config) {
        StringBuilder query = new StringBuilder();
        append(query, "min_profit", Long.toString(config.minProfit));
        append(query, "min_margin", Double.toString(config.minMargin));
        append(query, "min_confidence", config.minConfidence.toLowerCase(Locale.ROOT));
        if (config.maxPrice > 0) {
            append(query, "max_price", Long.toString(config.maxPrice));
        }
        if (config.purse > 0) {
            append(query, "purse", Long.toString(config.purse));
        }
        appendList(query, "categories", config.categories);
        appendList(query, "blacklist", config.blacklist);
        appendList(query, "whitelist", config.whitelist);
        append(query, "limit", Integer.toString(LIMIT));
        return query.toString();
    }

    private static void appendList(StringBuilder query, String key, List<String> values) {
        if (values == null || values.isEmpty()) {
            return;
        }
        append(query, key, String.join(",", values));
    }

    private static void append(StringBuilder query, String key, String value) {
        if (!query.isEmpty()) {
            query.append('&');
        }
        query.append(key).append('=').append(encode(value));
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
