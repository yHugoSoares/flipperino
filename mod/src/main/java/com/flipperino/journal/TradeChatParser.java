package com.flipperino.journal;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parses Hypixel trade chat lines into journal events. Pure and unit-testable. */
public final class TradeChatParser {
    private static final Pattern COLOR = Pattern.compile("§.");
    private static final Pattern PREFIX = Pattern.compile("^\\[[^]]+]\\s*");

    private static final Pattern PURCHASED = Pattern.compile(
            "^You purchased (.+?) for ([\\d,.]+[kKmMbB]?) coins?[.!]?$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern SOLD = Pattern.compile(
            "^You sold (.+?)(?: to .+?)? for ([\\d,.]+[kKmMbB]?) coins?[.!]?$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern AUCTION_SOLD = Pattern.compile(
            "^Your (?:BIN )?auction of (.+?) sold for ([\\d,.]+[kKmMbB]?) coins?[.!]?$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern WON = Pattern.compile(
            "^You won the auction for (.+?) with a bid of ([\\d,.]+[kKmMbB]?) coins?[.!]?$",
            Pattern.CASE_INSENSITIVE);

    public sealed interface Trade permits Purchase, Sale {
    }

    public record Purchase(String itemName, long price) implements Trade {
    }

    public record Sale(String itemName, long price) implements Trade {
    }

    private TradeChatParser() {
    }

    public static Trade parse(String message) {
        if (message == null || message.isBlank()) {
            return null;
        }
        String text = COLOR.matcher(message).replaceAll("").trim();
        String previous;
        do {
            previous = text;
            text = PREFIX.matcher(text).replaceFirst("").trim();
        } while (!text.equals(previous));
        if (!text.startsWith("You ") && !text.startsWith("Your auction")) {
            return null;
        }

        Trade purchase = match(PURCHASED, text, true);
        if (purchase != null) {
            return purchase;
        }
        Trade sold = match(SOLD, text, false);
        if (sold != null) {
            return sold;
        }
        Trade auctionSold = match(AUCTION_SOLD, text, false);
        if (auctionSold != null) {
            return auctionSold;
        }
        return match(WON, text, true);
    }

    public static String normalizeItemName(String value) {
        if (value == null) {
            return "";
        }
        String text = COLOR.matcher(value).replaceAll("").toLowerCase(Locale.ROOT);
        text = text.replace("✪", "").replace("'", "").replace("’", "");
        text = text.replaceAll("^(?:\\d+x?|x\\d+)\\s+", "");
        return text.replaceAll("\\s+", " ").trim();
    }

    private static Trade match(Pattern pattern, String text, boolean purchase) {
        Matcher matcher = pattern.matcher(text);
        if (!matcher.matches()) {
            return null;
        }
        String item = matcher.group(1).trim();
        long price = parseAmount(matcher.group(2));
        if (item.isEmpty() || price <= 0) {
            return null;
        }
        return purchase ? new Purchase(item, price) : new Sale(item, price);
    }

    static long parseAmount(String value) {
        String text = value.replace(",", "").trim().toLowerCase(Locale.ROOT);
        long multiplier = 1L;
        if (text.endsWith("k")) {
            multiplier = 1_000L;
            text = text.substring(0, text.length() - 1);
        } else if (text.endsWith("m")) {
            multiplier = 1_000_000L;
            text = text.substring(0, text.length() - 1);
        } else if (text.endsWith("b")) {
            multiplier = 1_000_000_000L;
            text = text.substring(0, text.length() - 1);
        }
        try {
            double number = Double.parseDouble(text);
            return Math.round(number * multiplier);
        } catch (NumberFormatException exception) {
            return 0L;
        }
    }
}
