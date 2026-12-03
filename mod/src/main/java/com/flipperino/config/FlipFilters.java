package com.flipperino.config;

import com.flipperino.feed.Opportunity;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Advanced filter file, compatible with the shared flip-filter template.
 *
 * <p>Stored as {@code config/flipperino-filters.json}. The file is intentionally independent of
 * the general settings so it can be copied between profiles or edited by hand. Missing values fall
 * back to the template defaults during {@link #normalize()}.
 */
public final class FlipFilters {
    public List<String> whitelist = new ArrayList<>();
    public List<String> blacklist = new ArrayList<>();
    public long minProfit = 0L;
    public double minProfitPercent = 0.0;
    public int minVolume = 0;
    public long maxCost = 0L;
    public boolean lbin = true;
    public Mod mod = new Mod();
    public Visibility visibility = new Visibility();
    public int finders = 2;
    public String changer = "a0222808-6f3a-4e14-b1a4-dc4435bb8aab";
    public boolean blockHighCompetition = true;

    public static final class Mod {
        public boolean justProfit = false;
        public boolean soundOnFlip = true;
        public boolean shortNumbers = false;
        public boolean blockTenSecMsg = false;
        public String format = "";
        public boolean chat = true;
        public boolean countdown = false;
    }

    public static final class Visibility {
        public boolean cost = true;
        public boolean estProfit = true;
        public boolean lbin = false;
        public boolean slbin = false;
        public boolean medPrice = true;
        public boolean seller = false;
        public boolean volume = true;
        public int extraFields = 3;
        public boolean profitPercent = true;
        public boolean sellerOpenBtn = true;
        public boolean lore = false;
        public boolean copySuccessMessage = true;
        public boolean links = true;
    }

    public static FlipFilters defaults() {
        return new FlipFilters().normalize();
    }

    /** Legacy bridge for callers that only have the general settings. */
    public static FlipFilters fromConfig(FlipperinoConfig config) {
        FlipFilters filters = defaults();
        filters.minProfit = Math.max(0L, config.minProfit);
        filters.minProfitPercent = Math.max(0.0, config.minMargin * 100.0);
        filters.maxCost = Math.max(0L, config.maxPrice);
        filters.whitelist = new ArrayList<>(config.whitelist);
        filters.blacklist = new ArrayList<>(config.blacklist);
        return filters.normalize();
    }

    public FlipFilters copy() {
        normalize();
        FlipFilters copy = new FlipFilters();
        copy.whitelist = new ArrayList<>(whitelist == null ? List.of() : whitelist);
        copy.blacklist = new ArrayList<>(blacklist == null ? List.of() : blacklist);
        copy.minProfit = minProfit;
        copy.minProfitPercent = minProfitPercent;
        copy.minVolume = minVolume;
        copy.maxCost = maxCost;
        copy.lbin = lbin;
        copy.mod = new Mod();
        copy.mod.justProfit = mod.justProfit;
        copy.mod.soundOnFlip = mod.soundOnFlip;
        copy.mod.shortNumbers = mod.shortNumbers;
        copy.mod.blockTenSecMsg = mod.blockTenSecMsg;
        copy.mod.format = mod.format;
        copy.mod.chat = mod.chat;
        copy.mod.countdown = mod.countdown;
        copy.visibility = new Visibility();
        copy.visibility.cost = visibility.cost;
        copy.visibility.estProfit = visibility.estProfit;
        copy.visibility.lbin = visibility.lbin;
        copy.visibility.slbin = visibility.slbin;
        copy.visibility.medPrice = visibility.medPrice;
        copy.visibility.seller = visibility.seller;
        copy.visibility.volume = visibility.volume;
        copy.visibility.extraFields = visibility.extraFields;
        copy.visibility.profitPercent = visibility.profitPercent;
        copy.visibility.sellerOpenBtn = visibility.sellerOpenBtn;
        copy.visibility.lore = visibility.lore;
        copy.visibility.copySuccessMessage = visibility.copySuccessMessage;
        copy.visibility.links = visibility.links;
        copy.finders = finders;
        copy.changer = changer;
        copy.blockHighCompetition = blockHighCompetition;
        return copy;
    }

    public FlipFilters normalize() {
        if (mod == null) {
            mod = new Mod();
        }
        if (visibility == null) {
            visibility = new Visibility();
        }
        whitelist = normalizeItemIds(whitelist);
        blacklist = normalizeItemIds(blacklist);
        minProfit = Math.max(0L, minProfit);
        minProfitPercent = Math.round(clamp(minProfitPercent, 0.0, 100.0) * 100.0) / 100.0;
        minVolume = Math.max(0, minVolume);
        maxCost = Math.max(0L, maxCost);
        finders = (int) clamp(finders, 1, 8);
        changer = changer == null ? "" : changer.trim();
        mod.format = mod.format == null ? "" : mod.format;
        visibility.extraFields = (int) clamp(visibility.extraFields, 0, 8);
        return this;
    }

    public double minMarginFraction() {
        return minProfitPercent / 100.0;
    }

    public boolean matches(Opportunity opportunity, FlipperinoConfig config) {
        if (opportunity == null || !opportunity.isValid()) {
            return false;
        }
        if (opportunity.netProfit() < Math.max(config.minProfit, minProfit)) {
            return false;
        }
        double margin = Math.max(config.minMargin, minMarginFraction());
        if (opportunity.margin() < margin) {
            return false;
        }
        if (opportunity.volume() < minVolume) {
            return false;
        }
        if (maxCost > 0 && opportunity.buyPrice() > maxCost) {
            return false;
        }
        if (blockHighCompetition && opportunity.activeDepth() > 10) {
            return false;
        }

        String itemId = opportunity.item().itemId().toUpperCase(Locale.ROOT);
        if (blacklist.contains(itemId) || config.blacklist.contains(itemId)) {
            return false;
        }
        List<String> allowed = whitelist.isEmpty() ? config.whitelist : whitelist;
        if (!allowed.isEmpty() && !allowed.contains(itemId)) {
            return false;
        }
        return config.categories.isEmpty()
                || config.categories.contains(opportunity.item().category());
    }

    private static List<String> normalizeItemIds(List<String> values) {
        List<String> result = new ArrayList<>();
        if (values == null) {
            return result;
        }
        for (String value : values) {
            if (value == null) {
                continue;
            }
            String itemId = value.trim().toUpperCase(Locale.ROOT);
            if (!itemId.isEmpty() && !result.contains(itemId)) {
                result.add(itemId);
            }
        }
        return result;
    }

    private static double clamp(double value, double minimum, double maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }
}
