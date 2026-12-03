# Trade journal

The journal records trades the player explicitly confirms. It never infers a purchase from chat, a
packet, or GUI state, and it never performs a trade action.

## Workflow

1. Click **Why** on a chat alert (or run `/flipperino why <auctionId>`) and click **Log buy** in the
   explanation panel.
   - Captures auction id, item id/name/tier/category/feature hash, buy price, estimated resale,
     estimated net profit, confidence, risk flags, and the purchase timestamp.
   - Duplicate auction ids are rejected.
2. After the item sells, open `F10` → the entry → enter the **gross sale price**.
   - **Use est** fills the original estimated resale as a starting point.
   - **Mark sold** applies the dated fee schedule and stores the sale timestamp.
3. The journal recomputes realized profit and estimate error.

## Storage

`config/flipperino-journal.json`:

```json
{
  "entries": [
    {
      "id": "uuid",
      "auctionId": "auction-id",
      "itemId": "HYPERION",
      "itemName": "Heroic Hyperion",
      "tier": "MYTHIC",
      "category": "DUNGEON_WEAPON",
      "featureHash": "9f2c4a7d1e5b8c30",
      "buyPrice": 4200000,
      "estimatedResale": 5600000,
      "estimatedNetProfit": 1305000,
      "confidence": "high",
      "riskFlags": [],
      "boughtAt": "2026-11-21T12:00:00Z",
      "soldAt": "2026-11-21T22:00:00Z",
      "salePrice": 5600000
    }
  ]
}
```

A malformed file starts an empty journal and logs a warning.

## Fees

Realized profit uses the same dated schedule as the backend, mirrored in `journal/TradeFees.java`:

| Resale price | Listing fee |
| --- | --- |
| 0–9,999,999 | 1% |
| 10,000,000–100,000,000 | 2% |
| 100,000,001+ | 2.5% |

Collection tax is 1% above 1,000,000, capped so the seller nets at least 1,000,000. Rounding is
floored. Schedule date: **2026-11-20**, source: Hypixel SkyBlock Wiki, **docs-only verification**.
The server explanation and the journal therefore agree today, but both must be updated together if
the fees change.

```
net = salePrice - listingFee(salePrice) - collectionTax(salePrice)
realizedProfit = net - buyPrice
```

## Statistics

| Metric | Definition |
| --- | --- |
| Open count / invested | Unsold entries and their buy-price sum |
| Open estimated profit | Sum of `estimatedNetProfit` for unsold entries |
| Sold count / invested | Sold entries and their buy-price sum |
| Realized revenue | Sum of fee-adjusted net sale proceeds |
| Realized profit | Revenue minus buy prices |
| ROI | Realized profit / sold invested |
| Win rate | Sold entries with positive profit / sold entries |
| Average hold | Mean hours from buy timestamp to sale timestamp |
| MAE | Mean absolute `realizedProfit - estimatedNetProfit` |
| Bias | Mean signed estimate error (positive means the estimate was conservative) |

The journal screen filters All / Open / Sold and sorts newest purchases first.

## Limits

- Manual confirmation only; there is no chat scraping or purchase detection.
- Sale price is gross; fees are applied by the mod.
- Sold entries cannot be re-priced; delete and re-log if the price was entered incorrectly.
- The journal is client-local and not synced across machines.
