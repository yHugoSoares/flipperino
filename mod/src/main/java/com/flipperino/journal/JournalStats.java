package com.flipperino.journal;

import java.util.List;

/** Aggregated journal metrics. Money values are coins. */
public final class JournalStats {
    private JournalStats() {
    }

    public record Stats(
            int openCount,
            long openInvested,
            long openEstimatedProfit,
            int soldCount,
            long soldInvested,
            long realizedRevenue,
            long realizedProfit,
            double roi,
            double winRate,
            double averageHoldHours,
            double meanAbsoluteEstimateError,
            double meanEstimateBias) {
    }

    public static Stats compute(List<JournalEntry> entries) {
        int openCount = 0;
        long openInvested = 0;
        long openEstimatedProfit = 0;
        int soldCount = 0;
        long soldInvested = 0;
        long realizedRevenue = 0;
        long realizedProfit = 0;
        int wins = 0;
        double holdTotal = 0;
        int holdSamples = 0;
        double absoluteError = 0;
        double bias = 0;

        for (JournalEntry entry : entries) {
            if (entry == null) {
                continue;
            }
            if (!entry.isSold()) {
                openCount++;
                openInvested += entry.buyPrice;
                openEstimatedProfit += entry.estimatedNetProfit;
                continue;
            }

            long profit = entry.realizedProfit();
            soldCount++;
            soldInvested += entry.buyPrice;
            realizedRevenue += entry.realizedRevenue();
            realizedProfit += profit;
            if (profit > 0) {
                wins++;
            }
            double hold = entry.holdHours();
            if (hold > 0) {
                holdTotal += hold;
                holdSamples++;
            }
            long error = profit - entry.estimatedNetProfit;
            absoluteError += Math.abs(error);
            bias += error;
        }

        double roi = soldInvested > 0 ? (double) realizedProfit / soldInvested : 0.0;
        double winRate = soldCount > 0 ? (double) wins / soldCount : 0.0;
        double averageHold = holdSamples > 0 ? holdTotal / holdSamples : 0.0;
        double mae = soldCount > 0 ? absoluteError / soldCount : 0.0;
        double meanBias = soldCount > 0 ? bias / soldCount : 0.0;

        return new Stats(
                openCount,
                openInvested,
                openEstimatedProfit,
                soldCount,
                soldInvested,
                realizedRevenue,
                realizedProfit,
                roi,
                winRate,
                averageHold,
                mae,
                meanBias);
    }
}
