package com.flipperino.journal;

import com.flipperino.feed.Opportunity;
import com.flipperino.util.AuctionIds;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Persists manually confirmed purchases and sales. */
public final class JournalManager {
    private static final Logger LOGGER = LoggerFactory.getLogger("flipperino/journal");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path path;
    private final List<JournalEntry> entries = new ArrayList<>();
    private long version;

    public JournalManager(Path path) {
        this.path = path;
        load();
    }

    public synchronized List<JournalEntry> all() {
        return List.copyOf(entries);
    }

    public synchronized long version() {
        return version;
    }

    public synchronized JournalEntry find(String id) {
        for (JournalEntry entry : entries) {
            if (entry.id.equals(id)) {
                return entry;
            }
        }
        return null;
    }

    public synchronized boolean hasEntry(String auctionId) {
        for (JournalEntry entry : entries) {
            if (auctionId.equals(entry.auctionId)) {
                return true;
            }
        }
        return false;
    }

    public synchronized boolean logPurchase(Opportunity opportunity, Instant now) {
        if (opportunity == null || !opportunity.isValid() || hasEntry(opportunity.auctionId())) {
            return false;
        }
        entries.add(JournalEntry.fromOpportunity(opportunity, now));
        version++;
        save();
        return true;
    }

    /** Logs a purchase seen in chat that does not match a known opportunity. */
    public synchronized boolean logExternalPurchase(
            String itemName, long buyPrice, Instant now) {
        if (itemName == null || itemName.isBlank() || buyPrice <= 0) {
            return false;
        }
        String normalized = TradeChatParser.normalizeItemName(itemName);
        for (JournalEntry entry : entries) {
            if (!entry.isSold()
                    && entry.buyPrice == buyPrice
                    && TradeChatParser.normalizeItemName(entry.itemName).equals(normalized)) {
                return false;
            }
        }
        JournalEntry entry = new JournalEntry();
        entry.auctionId = "chat-" + UUID.randomUUID().toString().replace("-", "");
        entry.itemId = "UNKNOWN";
        entry.itemName = itemName.trim();
        entry.tier = "UNKNOWN";
        entry.category = "UNKNOWN";
        entry.featureHash = "";
        entry.buyPrice = buyPrice;
        entry.estimatedResale = 0L;
        entry.estimatedNetProfit = 0L;
        entry.confidence = "low";
        entry.riskFlags = new ArrayList<>();
        entry.boughtAt = now.toString();
        entries.add(entry);
        version++;
        save();
        return true;
    }

    /** Newest open entry matching an item name, used to match a chat sale. */
    public synchronized JournalEntry findOpenByItem(String itemName) {
        String normalized = TradeChatParser.normalizeItemName(itemName);
        if (normalized.isEmpty()) {
            return null;
        }
        JournalEntry best = null;
        for (JournalEntry entry : entries) {
            if (entry.isSold()) {
                continue;
            }
            String candidate = TradeChatParser.normalizeItemName(entry.itemName);
            if (candidate.equals(normalized)
                    || candidate.contains(normalized)
                    || normalized.contains(candidate)) {
                if (best == null || entry.boughtInstant() != null
                        && (best.boughtInstant() == null
                        || entry.boughtInstant().isAfter(best.boughtInstant()))) {
                    best = entry;
                }
            }
        }
        return best;
    }

    public synchronized boolean markSold(String id, long salePrice, Instant now) {
        JournalEntry entry = find(id);
        if (entry == null || salePrice <= 0) {
            return false;
        }
        entry.salePrice = salePrice;
        entry.soldAt = now.toString();
        version++;
        save();
        return true;
    }

    public synchronized boolean delete(String id) {
        boolean removed = entries.removeIf(entry -> entry.id.equals(id));
        if (removed) {
            version++;
            save();
        }
        return removed;
    }

    public Path path() {
        return path;
    }

    private void load() {
        if (!Files.exists(path)) {
            return;
        }
        try {
            Data data = GSON.fromJson(Files.readString(path, StandardCharsets.UTF_8), Data.class);
            if (data != null && data.entries != null) {
                for (JournalEntry entry : data.entries) {
                    if (entry != null
                            && entry.id != null
                            && AuctionIds.isValid(entry.auctionId)) {
                        entries.add(entry);
                    }
                }
            }
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("failed to read {}; starting with an empty journal", path, exception);
        }
    }

    private synchronized void save() {
        try {
            Path parent = path.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Data data = new Data();
            data.entries = new ArrayList<>(entries);
            Files.writeString(path, GSON.toJson(data), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            LOGGER.warn("failed to save {}", path, exception);
        }
    }

    private static final class Data {
        private List<JournalEntry> entries = new ArrayList<>();
    }
}
