package com.flipperino.journal;

import com.flipperino.config.FlipperinoConfig;
import com.flipperino.feed.Opportunity;
import com.flipperino.feed.OpportunityStore;
import java.time.Instant;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Passively mirrors Hypixel purchase/sale chat into the journal. Never performs an action. */
public final class JournalTracker {
    private static final Logger LOGGER = LoggerFactory.getLogger("flipperino/journal");
    private static final double PRICE_TOLERANCE = 0.15;

    private final Supplier<FlipperinoConfig> config;
    private final OpportunityStore store;
    private final JournalManager journal;

    public JournalTracker(
            Supplier<FlipperinoConfig> config,
            OpportunityStore store,
            JournalManager journal) {
        this.config = config;
        this.store = store;
        this.journal = journal;
    }

    public void onGameMessage(String message) {
        if (!config.get().autoJournal) {
            return;
        }
        TradeChatParser.Trade trade = TradeChatParser.parse(message);
        if (trade instanceof TradeChatParser.Purchase purchase) {
            onPurchase(purchase);
        } else if (trade instanceof TradeChatParser.Sale sale) {
            onSale(sale);
        }
    }

    private void onPurchase(TradeChatParser.Purchase purchase) {
        Opportunity matched = matchOpportunity(purchase.itemName(), purchase.price());
        if (matched != null) {
            if (journal.logPurchase(matched, Instant.now())) {
                LOGGER.debug("journal: auto-logged {} for {}", purchase.itemName(),
                        purchase.price());
            }
            return;
        }
        if (journal.logExternalPurchase(purchase.itemName(), purchase.price(), Instant.now())) {
            LOGGER.debug("journal: auto-logged external {} for {}", purchase.itemName(),
                    purchase.price());
        }
    }

    private void onSale(TradeChatParser.Sale sale) {
        JournalEntry entry = journal.findOpenByItem(sale.itemName());
        if (entry != null && journal.markSold(entry.id, sale.price(), Instant.now())) {
            LOGGER.debug("journal: marked {} sold for {}", sale.itemName(), sale.price());
        }
    }

    private Opportunity matchOpportunity(String itemName, long price) {
        String normalized = TradeChatParser.normalizeItemName(itemName);
        Opportunity best = null;
        int bestScore = 0;
        for (Opportunity opportunity : store.all()) {
            String candidate = TradeChatParser.normalizeItemName(opportunity.item().name());
            int nameScore = candidate.equals(normalized)
                    ? 2
                    : candidate.contains(normalized) || normalized.contains(candidate) ? 1 : 0;
            if (nameScore == 0) {
                continue;
            }
            long difference = Math.abs(opportunity.buyPrice() - price);
            if (difference > Math.max(price, 1L) * PRICE_TOLERANCE) {
                continue;
            }
            int score = nameScore * 10 - (int) (difference * 5 / Math.max(price, 1L));
            if (score > bestScore) {
                bestScore = score;
                best = opportunity;
            }
        }
        return best;
    }
}
