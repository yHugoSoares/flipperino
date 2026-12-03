package com.flipperino.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * User-facing settings. Public fields keep Gson serialization simple and let the Milestone 7
 * config screen mutate the same object before saving.
 */
public final class FlipperinoConfig {
    public static final String DEFAULT_SERVER_URL = "ws://127.0.0.1:8000/ws/opportunities";
    private static final Set<String> CATEGORIES = Set.of(
            "PET",
            "DUNGEON_WEAPON",
            "DRILL",
            "MINING_ARMOR",
            "FORAGING_TOOL",
            "FORAGING_ARMOR",
            "FISHING",
            "ACCESSORY");
    private static final Set<String> CONFIDENCE = Set.of("low", "med", "high");
    private static final Set<String> CHAT_DETAIL = Set.of("detailed", "normal", "simplified");
    private static final Set<String> SORTS = Set.of(
            "profit", "margin", "confidence", "ending", "price", "name", "age");

    public String serverUrl = DEFAULT_SERVER_URL;
    public long minProfit = 500_000L;
    public double minMargin = 0.10;
    public String minConfidence = "med";
    public long maxPrice = 0L;
    public long purse = 0L;
    public List<String> categories = new ArrayList<>();
    public List<String> blacklist = new ArrayList<>();
    public List<String> whitelist = new ArrayList<>();

    public boolean alertsEnabled = true;
    public boolean chatAlerts = true;
    public boolean autoJournal = true;
    public boolean toastEnabled = true;
    public boolean alertSound = true;
    public int toastSeconds = 12;
    /** Chat alert verbosity: detailed, normal, or simplified. */
    public String chatDetail = "normal";
    public boolean doNotDisturb = false;
    public int alertCooldownSeconds = 15;
    public int maxAlertsPerMinute = 6;
    public int scanIntervalSeconds = 60;
    public int fastPollSeconds = 5;

    public boolean showHud = true;
    public boolean colorblind = false;
    public int hudX = 4;
    public int hudY = 4;
    public int hudScale = 100;
    /** Persisted sort key for future deal views. */
    public String sort = "profit";

    public static FlipperinoConfig defaults() {
        return new FlipperinoConfig().normalize();
    }

    public FlipperinoConfig copy() {
        FlipperinoConfig copy = new FlipperinoConfig();
        copy.serverUrl = serverUrl;
        copy.minProfit = minProfit;
        copy.minMargin = minMargin;
        copy.minConfidence = minConfidence;
        copy.maxPrice = maxPrice;
        copy.purse = purse;
        copy.categories = new ArrayList<>(categories == null ? List.of() : categories);
        copy.blacklist = new ArrayList<>(blacklist == null ? List.of() : blacklist);
        copy.whitelist = new ArrayList<>(whitelist == null ? List.of() : whitelist);
        copy.alertsEnabled = alertsEnabled;
        copy.chatAlerts = chatAlerts;
        copy.autoJournal = autoJournal;
        copy.toastEnabled = toastEnabled;
        copy.toastSeconds = toastSeconds;
        copy.chatDetail = chatDetail;
        copy.alertSound = alertSound;
        copy.doNotDisturb = doNotDisturb;
        copy.alertCooldownSeconds = alertCooldownSeconds;
        copy.maxAlertsPerMinute = maxAlertsPerMinute;
        copy.scanIntervalSeconds = scanIntervalSeconds;
        copy.fastPollSeconds = fastPollSeconds;
        copy.showHud = showHud;
        copy.colorblind = colorblind;
        copy.hudX = hudX;
        copy.hudY = hudY;
        copy.hudScale = hudScale;
        copy.sort = sort;
        return copy;
    }

    public FlipperinoConfig normalize() {
        serverUrl = normalizeUrl(serverUrl);
        minProfit = Math.max(0L, minProfit);
        minMargin = clamp(minMargin, 0.0, 1.0);
        minConfidence = normalizeConfidence(minConfidence);
        maxPrice = Math.max(0L, maxPrice);
        purse = Math.max(0L, purse);
        categories = normalizeCategories(categories);
        blacklist = normalizeItemIds(blacklist);
        whitelist = normalizeItemIds(whitelist);

        toastSeconds = (int) clamp(toastSeconds, 3, 60);
        String detail = chatDetail == null ? "" : chatDetail.trim().toLowerCase(Locale.ROOT);
        chatDetail = CHAT_DETAIL.contains(detail) ? detail : "normal";
        hudScale = (int) clamp(hudScale, 75, 150);
        sort = SORTS.contains(sort == null ? "" : sort) ? sort : "profit";
        alertCooldownSeconds = (int) clamp(alertCooldownSeconds, 0, 3_600);
        maxAlertsPerMinute = (int) clamp(maxAlertsPerMinute, 1, 60);
        scanIntervalSeconds = (int) clamp(scanIntervalSeconds, 30, 3_600);
        fastPollSeconds = (int) clamp(fastPollSeconds, 3, 60);
        hudX = (int) Math.max(0, hudX);
        hudY = (int) Math.max(0, hudY);
        return this;
    }

    /** Zero means "no cap"; otherwise the lower of maxPrice and purse applies. */
    public long effectivePriceCap() {
        if (maxPrice > 0 && purse > 0) {
            return Math.min(maxPrice, purse);
        }
        return Math.max(maxPrice, purse);
    }

    private static String normalizeUrl(String value) {
        String text = value == null ? "" : value.trim();
        if (!text.startsWith("ws://") && !text.startsWith("wss://")) {
            return DEFAULT_SERVER_URL;
        }
        return text;
    }

    private static String normalizeConfidence(String value) {
        String text = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        return CONFIDENCE.contains(text) ? text : "med";
    }

    private static List<String> normalizeCategories(List<String> values) {
        List<String> result = new ArrayList<>();
        if (values != null) {
            for (String value : values) {
                if (value == null) {
                    continue;
                }
                String category = value.trim().toUpperCase(Locale.ROOT);
                if (CATEGORIES.contains(category) && !result.contains(category)) {
                    result.add(category);
                }
            }
        }
        return result;
    }

    private static List<String> normalizeItemIds(List<String> values) {
        List<String> result = new ArrayList<>();
        if (values != null) {
            for (String value : values) {
                if (value == null) {
                    continue;
                }
                String itemId = value.trim().toUpperCase(Locale.ROOT);
                if (!itemId.isEmpty() && !result.contains(itemId)) {
                    result.add(itemId);
                }
            }
        }
        return result;
    }

    private static double clamp(double value, double minimum, double maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }
}
