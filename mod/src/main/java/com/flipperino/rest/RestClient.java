package com.flipperino.rest;

import com.flipperino.config.FlipperinoConfig;
import com.flipperino.feed.EnvelopeParser;
import com.flipperino.feed.FeedUrl;
import com.flipperino.feed.Opportunity;
import com.flipperino.market.ExplanationProvider;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.slf4j.Logger;

/** Minimal async REST client for explanations and a manual flip-list refresh. */
public final class RestClient implements ExplanationProvider {
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final int MAX_RESPONSE_BYTES = 8 * 1024 * 1024;

    private final Supplier<FlipperinoConfig> config;
    private final Executor uiExecutor;
    private final Logger logger;
    private final HttpClient httpClient;

    public RestClient(
            Supplier<FlipperinoConfig> config,
            Executor uiExecutor,
            Logger logger) {
        this.config = config;
        this.uiExecutor = uiExecutor;
        this.logger = logger;
        this.httpClient = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
    }

    public record Result<T>(T value, String error) {
        public static <T> Result<T> ok(T value) {
            return new Result<>(value, null);
        }

        public static <T> Result<T> fail(String error) {
            return new Result<>(null, error);
        }

        public boolean isSuccess() {
            return error == null;
        }
    }

    public void fetchExplanation(
            String auctionId,
            Consumer<Result<ValuationExplanation>> callback) {
        String url = baseUrl(config.get())
                + "/valuations/"
                + URLEncoder.encode(auctionId, StandardCharsets.UTF_8);
        get(url, body -> {
            try {
                return Result.ok(parseExplanation(body));
            } catch (RuntimeException exception) {
                return Result.<ValuationExplanation>fail("invalid explanation response");
            }
        }, callback);
    }

    public void fetchOpportunities(Consumer<Result<List<Opportunity>>> callback) {
        String url = baseUrl(config.get())
                + "/opportunities?"
                + FeedUrl.query(config.get());
        get(url, body -> {
            try {
                return Result.ok(parseOpportunities(body));
            } catch (RuntimeException exception) {
                return Result.<List<Opportunity>>fail("invalid opportunities response");
            }
        }, callback);
    }

    public static String baseUrl(FlipperinoConfig config) {
        URI uri;
        try {
            uri = URI.create(config.serverUrl.trim());
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("invalid server URL", exception);
        }
        String host = uri.getHost();
        if (host == null) {
            throw new IllegalArgumentException("server URL has no host");
        }
        String scheme = "wss".equalsIgnoreCase(uri.getScheme()) ? "https" : "http";
        int port = uri.getPort();
        return scheme + "://" + host + (port > 0 ? ":" + port : "");
    }

    public static ValuationExplanation parseExplanation(String json) {
        JsonObject object = parseObject(json);
        JsonObject fees = requiredObject(object, "fees");
        JsonObject resale = requiredObject(object, "resale");
        JsonObject comparables = requiredObject(object, "comparables");

        return new ValuationExplanation(
                requiredString(object, "auctionId"),
                requiredString(object, "itemId"),
                requiredString(object, "featureHash"),
                longValue(object, "buyPrice"),
                new ValuationExplanation.Fees(
                        longValue(fees, "listing"),
                        longValue(fees, "collection"),
                        longValue(fees, "total")),
                new ValuationExplanation.Resale(
                        longValue(resale, "low"),
                        longValue(resale, "median"),
                        longValue(resale, "high")),
                new ValuationExplanation.Comparables(
                        intValue(comparables, "count"),
                        intValue(comparables, "windowHours"),
                        booleanValue(comparables, "recencyWeighted")),
                requiredString(object, "confidence"),
                stringList(object, "warnings"),
                stringList(object, "reasoning"),
                requiredString(object, "modelVersion"),
                requiredString(object, "computedAt"));
    }

    public static List<Opportunity> parseOpportunities(String json) {
        JsonElement parsed;
        try {
            parsed = JsonParser.parseString(json);
        } catch (JsonParseException exception) {
            throw new IllegalArgumentException("response is not JSON", exception);
        }
        if (!parsed.isJsonArray()) {
            throw new IllegalArgumentException("response is not an array");
        }
        List<Opportunity> result = new ArrayList<>();
        JsonArray array = parsed.getAsJsonArray();
        for (JsonElement element : array) {
            if (!element.isJsonObject()) {
                continue;
            }
            try {
                result.add(EnvelopeParser.parseOpportunity(element.getAsJsonObject()));
            } catch (RuntimeException ignored) {
                // Skip one malformed entry rather than dropping the whole refresh.
            }
        }
        return result;
    }

    private <T> void get(
            String url,
            Parser<T> parser,
            Consumer<Result<T>> callback) {
        HttpRequest request;
        try {
            request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(TIMEOUT)
                    .header("Accept", "application/json")
                    .GET()
                    .build();
        } catch (RuntimeException exception) {
            deliver(callback, Result.fail("invalid request URL"));
            return;
        }

        httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray())
                .thenAccept(response -> {
                    if (response.statusCode() != 200) {
                        deliver(callback, Result.fail("HTTP " + response.statusCode()));
                        return;
                    }
                    byte[] body = response.body();
                    if (body.length > MAX_RESPONSE_BYTES) {
                        deliver(callback, Result.fail("response too large"));
                        return;
                    }
                    try {
                        deliver(callback, parser.parse(new String(body, StandardCharsets.UTF_8)));
                    } catch (RuntimeException exception) {
                        logger.warn("failed to parse {}: {}", url, exception.getMessage());
                        deliver(callback, Result.fail("invalid response"));
                    }
                })
                .exceptionally(error -> {
                    Throwable cause = error instanceof CompletionException && error.getCause() != null
                            ? error.getCause()
                            : error;
                    logger.warn("REST request failed: {}", cause.getMessage());
                    deliver(callback, Result.fail("backend unavailable"));
                    return null;
                });
    }

    private <T> void deliver(Consumer<Result<T>> callback, Result<T> result) {
        try {
            uiExecutor.execute(() -> callback.accept(result));
        } catch (RuntimeException exception) {
            logger.debug("UI executor rejected a REST callback", exception);
        }
    }

    @FunctionalInterface
    private interface Parser<T> {
        Result<T> parse(String body);
    }

    private static JsonObject parseObject(String json) {
        JsonElement parsed;
        try {
            parsed = JsonParser.parseString(json);
        } catch (JsonParseException exception) {
            throw new IllegalArgumentException("response is not JSON", exception);
        }
        if (!parsed.isJsonObject()) {
            throw new IllegalArgumentException("response is not an object");
        }
        return parsed.getAsJsonObject();
    }

    private static JsonObject requiredObject(JsonObject object, String key) {
        JsonElement value = object.get(key);
        if (value == null || !value.isJsonObject()) {
            throw new IllegalArgumentException("missing object: " + key);
        }
        return value.getAsJsonObject();
    }

    private static String requiredString(JsonObject object, String key) {
        JsonElement value = object.get(key);
        if (value == null || value.isJsonNull() || !value.isJsonPrimitive()) {
            throw new IllegalArgumentException("missing string: " + key);
        }
        return value.getAsString();
    }

    private static long longValue(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value == null || value.isJsonNull() ? 0L : value.getAsLong();
    }

    private static int intValue(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value == null || value.isJsonNull() ? 0 : value.getAsInt();
    }

    private static boolean booleanValue(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value != null && !value.isJsonNull() && value.getAsBoolean();
    }

    private static List<String> stringList(JsonObject object, String key) {
        JsonElement value = object.get(key);
        if (value == null || !value.isJsonArray()) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (JsonElement element : value.getAsJsonArray()) {
            if (element.isJsonPrimitive()) {
                result.add(element.getAsString());
            }
        }
        return result;
    }
}
