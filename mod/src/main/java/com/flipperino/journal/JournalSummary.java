package com.flipperino.journal;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Per-category journal totals plus CSV export. Pure so it can be tested without a client. */
public final class JournalSummary {
    public record Category(
            String category,
            int open,
            int sold,
            long invested,
            long realized) {
    }

    private JournalSummary() {
    }

    public static List<Category> byCategory(List<JournalEntry> entries) {
        Map<String, int[]> counts = new LinkedHashMap<>();
        Map<String, long[]> money = new LinkedHashMap<>();
        for (JournalEntry entry : entries) {
            String category = entry.category == null ? "UNKNOWN" : entry.category;
            counts.computeIfAbsent(category, ignored -> new int[2]);
            money.computeIfAbsent(category, ignored -> new long[2]);
            if (entry.isSold()) {
                counts.get(category)[1]++;
                money.get(category)[1] += entry.realizedProfit();
            } else {
                counts.get(category)[0]++;
                money.get(category)[0] += entry.buyPrice;
            }
        }

        List<Category> result = new ArrayList<>();
        for (String category : counts.keySet()) {
            result.add(new Category(
                    category,
                    counts.get(category)[0],
                    counts.get(category)[1],
                    money.get(category)[0],
                    money.get(category)[1]));
        }
        result.sort((first, second) -> Long.compare(
                Math.abs(second.realized() + second.invested()),
                Math.abs(first.realized() + first.invested())));
        return result;
    }

    public static String toCsv(List<JournalEntry> entries) {
        StringBuilder csv = new StringBuilder();
        csv.append("id,auction_id,item_id,item_name,tier,category,confidence,buy_price,")
                .append("estimated_resale,estimated_net_profit,sold_at,sale_price,")
                .append("realized_profit,hold_hours,estimate_error\n");
        for (JournalEntry entry : entries) {
            csv.append(csv(entry.id)).append(',')
                    .append(csv(entry.auctionId)).append(',')
                    .append(csv(entry.itemId)).append(',')
                    .append(csv(entry.itemName)).append(',')
                    .append(csv(entry.tier)).append(',')
                    .append(csv(entry.category)).append(',')
                    .append(csv(entry.confidence)).append(',')
                    .append(entry.buyPrice).append(',')
                    .append(entry.estimatedResale).append(',')
                    .append(entry.estimatedNetProfit).append(',')
                    .append(csv(entry.soldAt)).append(',')
                    .append(entry.salePrice).append(',')
                    .append(entry.isSold() ? entry.realizedProfit() : 0).append(',')
                    .append(String.format(Locale.ROOT, "%.2f", entry.holdHours())).append(',')
                    .append(entry.isSold() ? entry.estimateError() : 0)
                    .append('\n');
        }
        return csv.toString();
    }

    private static String csv(String value) {
        if (value == null) {
            return "";
        }
        if (value.indexOf(',') < 0 && value.indexOf('"') < 0 && value.indexOf('\n') < 0) {
            return value;
        }
        return '"' + value.replace("\"", "\"\"") + '"';
    }
}
