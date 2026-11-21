package com.flipperino.ui;

import com.flipperino.util.AuctionIds;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Persists watched auction ids in its own file so settings saves stay focused. */
public final class WatchlistManager {
    private static final Logger LOGGER = LoggerFactory.getLogger("flipperino/watchlist");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path path;
    private final Set<String> auctionIds = new LinkedHashSet<>();

    public WatchlistManager(Path path) {
        this.path = path;
        load();
    }

    public synchronized boolean contains(String auctionId) {
        return auctionIds.contains(auctionId);
    }

    public synchronized boolean toggle(String auctionId) {
        if (!AuctionIds.isValid(auctionId)) {
            return false;
        }
        boolean watched;
        if (auctionIds.remove(auctionId)) {
            watched = false;
        } else {
            auctionIds.add(auctionId);
            watched = true;
        }
        save();
        return watched;
    }

    public synchronized Set<String> all() {
        return Set.copyOf(auctionIds);
    }

    public synchronized int size() {
        return auctionIds.size();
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
            if (data != null && data.auctionIds != null) {
                for (String id : data.auctionIds) {
                    if (AuctionIds.isValid(id)) {
                        auctionIds.add(id);
                    }
                }
            }
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("failed to read {}; starting with an empty watchlist", path, exception);
        }
    }

    private synchronized void save() {
        try {
            Path parent = path.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Data data = new Data();
            data.auctionIds = new ArrayList<>(auctionIds);
            Files.writeString(path, GSON.toJson(data), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            LOGGER.warn("failed to save {}", path, exception);
        }
    }

    private static final class Data {
        private List<String> auctionIds = new ArrayList<>();
    }
}
