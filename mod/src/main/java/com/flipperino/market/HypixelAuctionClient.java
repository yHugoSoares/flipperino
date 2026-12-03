package com.flipperino.market;

import com.flipperino.util.AuctionIds;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;

/** Direct client for the public Hypixel auction endpoints, with concurrent page fetches. */
public final class HypixelAuctionClient {
    private static final String BASE = "https://api.hypixel.net";
    private static final Duration TIMEOUT = Duration.ofSeconds(20);
    private static final int PAGE_WORKERS = 6;
    /** Upper bounds so a hostile or broken response cannot exhaust the client heap. */
    private static final int MAX_PAGE_BYTES = 32 * 1024 * 1024;
    private static final int MAX_ENDED_BYTES = 4 * 1024 * 1024;

    private final Logger logger;
    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();
    private final ExecutorService pageExecutor = Executors.newFixedThreadPool(PAGE_WORKERS, runnable -> {
        Thread thread = new Thread(runnable, "flipperino-http");
        thread.setDaemon(true);
        return thread;
    });

    public HypixelAuctionClient(Logger logger) {
        this.logger = logger;
    }

    public record RawAuction(
            String auctionId,
            String itemName,
            String tier,
            String category,
            long startingBid,
            boolean bin,
            Instant endsAt,
            String itemBytes,
            String sellerUuid) {

        public RawAuction {
            sellerUuid = sellerUuid == null ? "" : sellerUuid;
        }

        public RawAuction(
                String auctionId,
                String itemName,
                String tier,
                String category,
                long startingBid,
                boolean bin,
                Instant endsAt,
                String itemBytes) {
            this(auctionId, itemName, tier, category, startingBid, bin, endsAt, itemBytes, "");
        }
    }

    public record Page(int page, int totalPages, List<RawAuction> auctions) {
    }

    public record EndedAuction(
            String auctionId,
            String buyer,
            long price,
            boolean bin,
            long soldAtEpochMillis) {
    }

    /** Full snapshot, typically 40k auctions across ~41 pages. */
    public List<RawAuction> fetchAll() throws InterruptedException {
        Page first = fetchPage(0);
        List<RawAuction> result = new ArrayList<>(first.auctions());
        List<CompletableFuture<Page>> futures = new ArrayList<>();
        for (int page = 1; page < first.totalPages(); page++) {
            int pageNumber = page;
            futures.add(CompletableFuture.supplyAsync(() -> {
                try {
                    return fetchPage(pageNumber);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(exception);
                }
            }, pageExecutor));
        }
        for (CompletableFuture<Page> future : futures) {
            result.addAll(future.join().auctions());
        }
        return result;
    }

    /** Fast poll for newly listed BINs. Page 0 is sorted by last updated. */
    public List<RawAuction> fetchNewest(int pages) throws InterruptedException {
        int count = Math.max(1, pages);
        Page first = fetchPage(0);
        List<RawAuction> result = new ArrayList<>(first.auctions());
        List<CompletableFuture<Page>> futures = new ArrayList<>();
        for (int page = 1; page < Math.min(count, first.totalPages()); page++) {
            int pageNumber = page;
            futures.add(CompletableFuture.supplyAsync(() -> {
                try {
                    return fetchPage(pageNumber);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(exception);
                }
            }, pageExecutor));
        }
        for (CompletableFuture<Page> future : futures) {
            result.addAll(future.join().auctions());
        }
        return result;
    }

    public Page fetchPage(int page) throws InterruptedException {
        URI uri = URI.create(BASE + "/v2/skyblock/auctions?page=" + page);
        for (int attempt = 0; attempt <= 2; attempt++) {
            try {
                HttpRequest request = HttpRequest.newBuilder(uri)
                        .timeout(TIMEOUT)
                        .header("User-Agent", "Flipperino/1.0 (standalone auction scanner)")
                        .header("Accept", "application/json")
                        .GET()
                        .build();
                HttpResponse<InputStream> response = client.send(
                        request,
                        HttpResponse.BodyHandlers.ofInputStream());
                try (InputStream body = response.body()) {
                    if (response.statusCode() == 429 || response.statusCode() >= 500) {
                        backoff(response, attempt);
                        continue;
                    }
                    if (response.statusCode() != 200) {
                        throw new IllegalStateException("HTTP " + response.statusCode());
                    }
                    return parsePage(readLimited(body, MAX_PAGE_BYTES));
                }
            } catch (IOException exception) {
                if (attempt == 2) {
                    throw new IllegalStateException("auction fetch failed", exception);
                }
                Thread.sleep(500L * (attempt + 1));
            }
        }
        throw new IllegalStateException("auction fetch failed");
    }

    /** Recently ended auctions, used to remove sold listings and record local sold history. */
    public List<EndedAuction> fetchEnded() throws InterruptedException {
        URI uri = URI.create(BASE + "/v2/skyblock/auctions_ended");
        for (int attempt = 0; attempt <= 1; attempt++) {
            try {
                HttpRequest request = HttpRequest.newBuilder(uri)
                        .timeout(TIMEOUT)
                        .header("User-Agent", "Flipperino/1.0 (standalone auction scanner)")
                        .header("Accept", "application/json")
                        .GET()
                        .build();
                HttpResponse<InputStream> response = client.send(
                        request,
                        HttpResponse.BodyHandlers.ofInputStream());
                try (InputStream body = response.body()) {
                    if (response.statusCode() == 429 || response.statusCode() >= 500) {
                        backoff(response, attempt);
                        continue;
                    }
                    if (response.statusCode() != 200) {
                        throw new IllegalStateException("HTTP " + response.statusCode());
                    }
                    return parseEnded(readLimited(body, MAX_ENDED_BYTES));
                }
            } catch (IOException exception) {
                if (attempt == 1) {
                    throw new IllegalStateException("ended auction fetch failed", exception);
                }
                Thread.sleep(500L);
            }
        }
        return List.of();
    }

    public java.util.Set<String> fetchEndedIds() throws InterruptedException {
        return fetchEnded().stream()
                .map(EndedAuction::auctionId)
                .collect(java.util.stream.Collectors.toSet());
    }

    public static List<EndedAuction> parseEnded(String json) {
        List<EndedAuction> ended = new ArrayList<>();
        JsonElement parsed = JsonParser.parseString(json);
        if (!parsed.isJsonObject()) {
            return ended;
        }
        JsonObject object = parsed.getAsJsonObject();
        JsonElement array = object.get("auctions");
        if (array == null || !array.isJsonArray()) {
            return ended;
        }
        for (JsonElement element : array.getAsJsonArray()) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject item = element.getAsJsonObject();
            String id = string(item, "auction_id");
            if (!AuctionIds.isValid(id)) {
                continue;
            }
            String buyer = string(item, "buyer");
            long price = item.has("price") ? item.get("price").getAsLong() : 0L;
            boolean bin = item.has("bin") && item.get("bin").getAsBoolean();
            long soldAt = item.has("timestamp") ? item.get("timestamp").getAsLong() : 0L;
            ended.add(new EndedAuction(id, buyer, price, bin, soldAt));
        }
        return ended;
    }

    public static Page parsePage(String json) {
        JsonElement parsed = JsonParser.parseString(json);
        if (!parsed.isJsonObject()) {
            throw new IllegalArgumentException("auction page is not an object");
        }
        JsonObject object = parsed.getAsJsonObject();
        if (!object.has("success") || !object.get("success").getAsBoolean()) {
            throw new IllegalArgumentException("auction page was not successful");
        }
        int page = object.has("page") ? object.get("page").getAsInt() : 0;
        int totalPages = object.has("totalPages") ? object.get("totalPages").getAsInt() : 0;
        JsonArray array = object.has("auctions") ? object.getAsJsonArray("auctions") : new JsonArray();
        List<RawAuction> auctions = new ArrayList<>(array.size());

        for (JsonElement element : array) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject item = element.getAsJsonObject();
            boolean bin = item.has("bin") && item.get("bin").getAsBoolean();
            if (!bin) {
                continue;
            }
            String id = string(item, "_id");
            if (id == null) {
                id = string(item, "uuid");
            }
            if (!AuctionIds.isValid(id)) {
                continue;
            }
            long startingBid = item.has("starting_bid") ? item.get("starting_bid").getAsLong() : 0L;
            if (startingBid <= 0) {
                continue;
            }
            Instant endsAt = item.has("end")
                    ? Instant.ofEpochMilli(item.get("end").getAsLong())
                    : null;
            auctions.add(new RawAuction(
                    id,
                    string(item, "item_name"),
                    string(item, "tier"),
                    string(item, "category"),
                    startingBid,
                    true,
                    endsAt,
                    string(item, "item_bytes"),
                    string(item, "auctioneer")));
        }
        return new Page(page, totalPages, List.copyOf(auctions));
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value == null || value.isJsonNull() ? null : value.getAsString();
    }

    private static String readLimited(InputStream stream, int maxBytes) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream(Math.min(maxBytes, 64 * 1024));
        byte[] chunk = new byte[16 * 1024];
        int total = 0;
        int read;
        while ((read = stream.read(chunk)) != -1) {
            total += read;
            if (total > maxBytes) {
                throw new IOException("response exceeded " + maxBytes + " bytes");
            }
            buffer.write(chunk, 0, read);
        }
        return buffer.toString(StandardCharsets.UTF_8);
    }

    private void backoff(HttpResponse<?> response, int attempt) throws InterruptedException {
        String retry = response.headers().firstValue("Retry-After").orElse("");
        long delay = 500L * (attempt + 1);
        if (!retry.isBlank()) {
            try {
                delay = Math.max(delay, (long) (Double.parseDouble(retry) * 1000));
            } catch (NumberFormatException ignored) {
                // Keep exponential fallback.
            }
        }
        logger.warn("auction page HTTP {}; retrying in {}ms", response.statusCode(), delay);
        Thread.sleep(Math.min(delay, 10_000L));
    }

    public void close() {
        pageExecutor.shutdownNow();
        try {
            pageExecutor.awaitTermination(2, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }
}
