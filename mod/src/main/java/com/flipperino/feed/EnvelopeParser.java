package com.flipperino.feed;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;

/** Parses envelope frames and opportunity payloads without relying on reflective Gson records. */
public final class EnvelopeParser {
    private EnvelopeParser() {
    }

    public record Envelope(String type, int sequence, JsonObject payload) {
    }

    public static Envelope parse(String text) {
        JsonElement parsed;
        try {
            parsed = JsonParser.parseString(text);
        } catch (JsonParseException exception) {
            throw new FeedParseException("frame is not valid JSON", exception);
        }
        if (!parsed.isJsonObject()) {
            throw new FeedParseException("frame is not a JSON object");
        }

        JsonObject object = parsed.getAsJsonObject();
        String type = string(object, "type");
        if (type == null || type.isBlank()) {
            throw new FeedParseException("frame has no type");
        }
        int sequence = 0;
        if (object.has("sequence") && object.get("sequence").isJsonPrimitive()) {
            try {
                sequence = object.get("sequence").getAsInt();
            } catch (NumberFormatException ignored) {
                sequence = 0;
            }
        }
        JsonObject payload = object.has("payload") && object.get("payload").isJsonObject()
                ? object.getAsJsonObject("payload")
                : new JsonObject();
        return new Envelope(type, sequence, payload);
    }

    public static List<Opportunity> parseSnapshot(JsonObject payload) {
        List<Opportunity> result = new ArrayList<>();
        JsonElement array = payload.get("opportunities");
        if (array == null || !array.isJsonArray()) {
            return result;
        }
        JsonArray items = array.getAsJsonArray();
        for (JsonElement item : items) {
            if (!item.isJsonObject()) {
                continue;
            }
            try {
                result.add(parseOpportunity(item.getAsJsonObject()));
            } catch (FeedParseException ignored) {
                // One malformed entry must not discard the whole snapshot.
            }
        }
        return result;
    }

    public static Opportunity parseOpportunity(JsonObject object) {
        JsonObject item = requiredObject(object, "item");
        JsonObject resale = requiredObject(object, "resale");

        Opportunity opportunity = new Opportunity(
                string(object, "id"),
                string(object, "auctionId"),
                new Opportunity.ItemInfo(
                        string(item, "itemId"),
                        string(item, "name"),
                        string(item, "tier"),
                        string(item, "category"),
                        string(item, "featureHash")),
                longValue(object, "buyPrice"),
                new Opportunity.Resale(
                        longValue(resale, "low"),
                        longValue(resale, "median"),
                        longValue(resale, "high")),
                longValue(object, "netProfit"),
                doubleValue(object, "margin"),
                string(object, "confidence"),
                doubleValue(object, "expectedHoldHours"),
                stringList(object, "riskFlags"),
                string(object, "endsAt"),
                string(object, "updatedAt"));

        if (!opportunity.isValid()) {
            throw new FeedParseException("opportunity payload is incomplete");
        }
        return opportunity;
    }

    private static JsonObject requiredObject(JsonObject object, String key) {
        JsonElement value = object.get(key);
        if (value == null || !value.isJsonObject()) {
            throw new FeedParseException("missing object: " + key);
        }
        return value.getAsJsonObject();
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        if (value == null || value.isJsonNull() || !value.isJsonPrimitive()) {
            return null;
        }
        return value.getAsString();
    }

    private static long longValue(JsonObject object, String key) {
        JsonElement value = object.get(key);
        if (value == null || value.isJsonNull() || !value.isJsonPrimitive()) {
            return 0L;
        }
        try {
            return value.getAsLong();
        } catch (NumberFormatException ignored) {
            return 0L;
        }
    }

    private static double doubleValue(JsonObject object, String key) {
        JsonElement value = object.get(key);
        if (value == null || value.isJsonNull() || !value.isJsonPrimitive()) {
            return 0.0;
        }
        try {
            return value.getAsDouble();
        } catch (NumberFormatException ignored) {
            return 0.0;
        }
    }

    private static List<String> stringList(JsonObject object, String key) {
        JsonElement value = object.get(key);
        if (value == null || !value.isJsonArray()) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (JsonElement item : value.getAsJsonArray()) {
            if (item.isJsonPrimitive()) {
                result.add(item.getAsString());
            }
        }
        return result;
    }

    public static final class FeedParseException extends RuntimeException {
        public FeedParseException(String message) {
            super(message);
        }

        public FeedParseException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
