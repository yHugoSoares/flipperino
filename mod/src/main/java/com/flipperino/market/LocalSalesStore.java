package com.flipperino.market;

import com.flipperino.util.AuctionIds;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Local sold history, built from the public ended-auction feed. */
public final class LocalSalesStore {
    private static final Logger LOGGER = LoggerFactory.getLogger("flipperino/sales");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Duration RETENTION = Duration.ofDays(30);
    private static final int MAX_SALES = 50_000;

    private final Path path;
    private final List<LocalSale> sales = new ArrayList<>();
    private final Set<String> auctionIds = new HashSet<>();
    private long version;

    public LocalSalesStore(Path path) {
        this.path = path;
        load();
    }

    public synchronized void addAll(List<LocalSale> newSales, Instant now) {
        boolean changed = false;
        for (LocalSale sale : newSales) {
            if (sale == null || !AuctionIds.isValid(sale.auctionId()) || sale.price() <= 0) {
                continue;
            }
            if (auctionIds.add(sale.auctionId())) {
                sales.add(sale);
                changed = true;
            }
        }
        if (!changed) {
            return;
        }

        long cutoff = now.minus(RETENTION).toEpochMilli();
        sales.removeIf(sale -> sale.soldAtEpochMillis() < cutoff);
        auctionIds.clear();
        for (LocalSale sale : sales) {
            auctionIds.add(sale.auctionId());
        }
        if (sales.size() > MAX_SALES) {
            sales.subList(0, sales.size() - MAX_SALES).clear();
            auctionIds.clear();
            for (LocalSale sale : sales) {
                auctionIds.add(sale.auctionId());
            }
        }
        version++;
        save();
    }

    public synchronized List<LocalSale> all() {
        return List.copyOf(sales);
    }

    public synchronized long version() {
        return version;
    }

    public synchronized int size() {
        return sales.size();
    }

    private void load() {
        if (!Files.exists(path)) {
            return;
        }
        try {
            Data data = GSON.fromJson(Files.readString(path, StandardCharsets.UTF_8), Data.class);
            if (data == null || data.sales == null) {
                return;
            }
            for (LocalSale sale : data.sales) {
                if (sale != null
                        && AuctionIds.isValid(sale.auctionId())
                        && auctionIds.add(sale.auctionId())) {
                    sales.add(sale);
                }
            }
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("failed to read {}; starting with empty sold history", path, exception);
        }
    }

    private void save() {
        try {
            Path parent = path.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Data data = new Data();
            data.sales = new ArrayList<>(sales);
            Files.writeString(path, GSON.toJson(data), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            LOGGER.warn("failed to save {}", path, exception);
        }
    }

    private static final class Data {
        private List<LocalSale> sales = new ArrayList<>();
    }
}
