package com.flipperino.market;

import com.flipperino.config.FlipFilters;
import com.flipperino.config.FlipperinoConfig;
import com.flipperino.feed.FeedStatus;
import com.flipperino.feed.Opportunity;
import com.flipperino.rest.RestClient;
import com.flipperino.rest.ValuationExplanation;
import com.flipperino.util.Coins;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.slf4j.Logger;

/**
 * Self-contained market feed: direct Hypixel API, local NBT features, active-BIN gap valuation.
 *
 * <p>Full snapshots run on an interval; a page-0 poll every few seconds catches new BINs. NBT is
 * decoded only for auction ids never seen before, so steady-state polling is network-bound.
 */
public final class LocalMarketFeed implements FeedControl, ExplanationProvider {
    private final Supplier<FlipperinoConfig> config;
    private final Supplier<FlipFilters> filters;
    private final Executor uiExecutor;
    private final Consumer<FeedStatus> statusListener;
    private final Consumer<List<Opportunity>> snapshotListener;
    private final Logger logger;
    private final HypixelAuctionClient client;
    private final LocalSalesStore salesStore;
    private final ScheduledExecutorService scheduler;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean scanning = new AtomicBoolean(false);

    private final Map<String, LocalFeatures> featureCache = new HashMap<>();
    private final Map<String, LocalItem> active = new HashMap<>();
    private volatile List<Opportunity> current = List.of();
    private volatile Map<String, ValuationExplanation> explanations = Map.of();
    private volatile FeedStatus status = FeedStatus.STOPPED;
    private volatile Instant lastScan;
    private volatile String lastError;
    private volatile int activeCount;
    private volatile Set<String> activeIds = Set.of();

    public LocalMarketFeed(
            Supplier<FlipperinoConfig> config,
            Supplier<FlipFilters> filters,
            Executor uiExecutor,
            Consumer<FeedStatus> statusListener,
            Consumer<List<Opportunity>> snapshotListener,
            LocalSalesStore salesStore,
            Logger logger) {
        this.config = config;
        this.filters = filters;
        this.uiExecutor = uiExecutor;
        this.statusListener = statusListener;
        this.snapshotListener = snapshotListener;
        this.salesStore = salesStore;
        this.logger = logger;
        this.client = new HypixelAuctionClient(logger);
        this.scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "flipperino-market");
            thread.setDaemon(true);
            return thread;
        });
    }

    @Override
    public void start() {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        publishStatus(FeedStatus.CONNECTING);
        scheduler.execute(() -> scan(true));
        scheduleFast();
        scheduleFull();
    }

    @Override
    public void stop() {
        if (!running.compareAndSet(true, false)) {
            return;
        }
        scheduler.shutdownNow();
        client.close();
        publishStatus(FeedStatus.STOPPED);
    }

    @Override
    public void restart() {
        refreshNow();
    }

    @Override
    public void refreshNow() {
        if (!running.get()) {
            start();
            return;
        }
        scheduler.execute(() -> scan(true));
    }

    @Override
    public FeedStatus status() {
        return status;
    }

    public List<Opportunity> current() {
        return current;
    }

    public int activeCount() {
        return activeCount;
    }

    public int salesCount() {
        return salesStore.size();
    }

    @Override
    public boolean isActive(String auctionId) {
        return activeIds.contains(auctionId);
    }

    public Instant lastScan() {
        return lastScan;
    }

    public String lastError() {
        return lastError;
    }

    @Override
    public void fetchExplanation(
            String auctionId,
            Consumer<RestClient.Result<ValuationExplanation>> callback) {
        ValuationExplanation explanation = explanations.get(auctionId);
        RestClient.Result<ValuationExplanation> result = explanation == null
                ? RestClient.Result.fail("no local valuation for this auction")
                : RestClient.Result.ok(explanation);
        uiExecutor.execute(() -> callback.accept(result));
    }

    private void scheduleFast() {
        if (!running.get()) {
            return;
        }
        int seconds = Math.max(3, config.get().fastPollSeconds);
        scheduler.schedule(() -> {
            if (!running.get()) {
                return;
            }
            scheduler.execute(() -> scan(false));
            scheduleFast();
        }, seconds, TimeUnit.SECONDS);
    }

    private void scheduleFull() {
        if (!running.get()) {
            return;
        }
        int seconds = Math.max(30, config.get().scanIntervalSeconds);
        scheduler.schedule(() -> {
            if (!running.get()) {
                return;
            }
            scheduler.execute(() -> scan(true));
            scheduleFull();
        }, seconds, TimeUnit.SECONDS);
    }

    private void scan(boolean full) {
        if (!running.get() || !scanning.compareAndSet(false, true)) {
            return;
        }
        long started = System.nanoTime();
        try {
            List<HypixelAuctionClient.RawAuction> raw = full
                    ? client.fetchAll()
                    : client.fetchNewest(1);
            Instant now = Instant.now();
            Map<String, LocalFeatures> nextCache = new HashMap<>(featureCache);
            Map<String, LocalItem> nextActive = full ? new HashMap<>() : new HashMap<>(active);
            Map<String, LocalItem> previousActive = new HashMap<>(active);
            Set<String> seen = new HashSet<>();
            boolean changed = false;
            Set<String> endedIds = new HashSet<>();
            List<LocalSale> newSales = new ArrayList<>();

            try {
                for (HypixelAuctionClient.EndedAuction ended : client.fetchEnded()) {
                    endedIds.add(ended.auctionId());
                    LocalItem soldItem = previousActive.get(ended.auctionId());
                    if (soldItem != null
                            && ended.bin()
                            && ended.buyer() != null
                            && ended.price() > 0) {
                        newSales.add(new LocalSale(
                                ended.auctionId(),
                                soldItem.itemId(),
                                soldItem.marketKey(),
                                soldItem.featureHash(),
                                soldItem.itemName(),
                                soldItem.tier(),
                                soldItem.category(),
                                ended.price(),
                                ended.soldAtEpochMillis()));
                    }
                }
            } catch (RuntimeException exception) {
                logger.debug("ended-feed refresh failed: {}", exception.getMessage());
            }

            for (HypixelAuctionClient.RawAuction auction : raw) {
                if (auction.endsAt() != null && !auction.endsAt().isAfter(now)) {
                    continue;
                }
                String id = auction.auctionId();
                if (endedIds.contains(id)) {
                    continue;
                }
                LocalFeatures features = nextCache.get(id);
                if (features == null) {
                    if (!LocalNameFilter.candidate(auction.itemName(), auction.category())) {
                        continue;
                    }
                    features = LocalNbtParser.parse(
                            auction.itemName(),
                            auction.tier(),
                            auction.itemBytes());
                    if (features == null) {
                        continue;
                    }
                    nextCache.put(id, features);
                    changed = true;
                }
                seen.add(id);
                LocalItem item = new LocalItem(
                        id,
                        auction.itemName() == null ? features.itemId() : auction.itemName(),
                        features.tier(),
                        features.category(),
                        features.itemId(),
                        features.featureHash(),
                        features.marketKey(),
                        auction.startingBid(),
                        auction.endsAt(),
                        auction.sellerUuid());
                nextActive.put(id, item);
            }

            if (full) {
                nextCache.keySet().retainAll(seen);
                nextActive.keySet().retainAll(seen);
            }
            for (String ended : endedIds) {
                if (nextActive.remove(ended) != null) {
                    changed = true;
                }
            }
            featureCache.clear();
            featureCache.putAll(nextCache);
            active.clear();
            active.putAll(nextActive);
            activeCount = active.size();
            activeIds = Set.copyOf(active.keySet());

            if (!newSales.isEmpty()) {
                salesStore.addAll(newSales, now);
                changed = true;
            }

            FlipperinoConfig settings = config.get();
            LocalOpportunityEngine.Scan scan = LocalOpportunityEngine.evaluate(
                    new ArrayList<>(active.values()),
                    settings,
                    filters.get(),
                    now,
                    salesStore.all());
            boolean listChanged = changed
                    || full
                    || !scan.opportunities().equals(current);
            current = scan.opportunities();
            explanations = scan.explanations();
            lastScan = now;
            lastError = null;

            if (listChanged) {
                List<Opportunity> snapshot = current;
                uiExecutor.execute(() -> snapshotListener.accept(snapshot));
            }
            if (status != FeedStatus.CONNECTED) {
                publishStatus(FeedStatus.CONNECTED);
            }
            long millis = (System.nanoTime() - started) / 1_000_000L;
            logger.info(
                    "local {} scan: {} auctions, {} active, {} opportunities in {}ms{}",
                    full ? "full" : "fast",
                    raw.size(),
                    activeCount,
                    current.size(),
                    millis,
                    current.isEmpty()
                            ? ""
                            : " | best " + current.get(0).item().name()
                                    + " +" + Coins.compact(current.get(0).netProfit()));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException exception) {
            lastError = exception.getMessage();
            logger.warn("local market scan failed: {}", exception.getMessage());
            publishStatus(running.get() ? FeedStatus.RECONNECTING : FeedStatus.STOPPED);
        } finally {
            scanning.set(false);
        }
    }

    private void publishStatus(FeedStatus next) {
        if (status == next) {
            return;
        }
        status = next;
        try {
            uiExecutor.execute(() -> statusListener.accept(next));
        } catch (RuntimeException exception) {
            logger.debug("UI executor rejected status update", exception);
        }
    }
}
