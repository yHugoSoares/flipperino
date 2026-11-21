# Valuation

**Standalone mod:** values the cheapest active identical BIN against the next-cheapest active BIN,
after fees. It does not use sold history yet.

**Optional backend:** the comparable-sales model below. It is not required by the mod.

**Status: backend v1 implemented (`valuation-v1`).** Fees are encoded from current documentation and
are explicitly marked **not verified in-game**; see the fee section.

## Inputs

- Listing under evaluation: canonical features, feature hash, buy price, first-seen time.
- Comparable sales: BIN sales of the same item id in the previous 168 hours, with a buyer and a
  positive price.
- Fee schedule: dated table (`valuation/fees.py`).

## Comparable selection

1. **Hard gates:** same item id, same category, BIN sale, sold strictly before the valuation time,
   inside the 7-day window. Auctions (bid sales) are excluded in v1.
2. **Similarity score** in `[0, 1]`, computed from price-relevant features only:

| Equipment component | Weight | Scoring |
| --- | --- | --- |
| Stars | 0.18 | linear closeness over 0–10 |
| Enchantments | 0.22 | level-distance ratio over the union of keys |
| Reforge | 0.08 | equal / not equal |
| Tier | 0.10 | equal / not equal |
| Gems + unlocked slots | 0.10 | Jaccard over `(slot, gem, quality)` and unlocked slots |
| Hot potato / fuming | 0.06 | closeness over 0–15 |
| Recombobulation | 0.04 | equal / not equal |
| Ability/power scrolls | 0.10 | Jaccard |
| Attributes | 0.05 | level-distance ratio |
| Dungeon quality | 0.05 | item tier, stat boost, dungeon level |
| Cosmetics/misc | 0.02 | skin, dye, shiny, Art of War, Etherwarp, tuning, stats book |

| Pet component | Weight | Scoring |
| --- | --- | --- |
| Pet type | 0.30 | **hard gate**: different types are never comparable |
| Tier | 0.20 | equal / not equal |
| Level | 0.25 | linear closeness over 0–200; unknown level scores 0.5 |
| Held item | 0.20 | equal / not equal |
| Candy used | 0.05 | equal / not equal |

3. Candidates below **0.80 similarity** are discarded; the best 50 are kept. Exact feature-hash
   matches are counted separately and reported in explanations.

### Active-market guard

Sold comparables alone can be stale or outliers. Before ranking, the engine also checks the live
market for the **same exact feature hash**:

- The target must be at or below the **lowest** active identical BIN. If another identical listing
  is cheaper, buying the target is pointless and it is excluded.
- The resale estimate is capped at the **next-lowest** active identical BIN (excluding the target),
  because that is the realistic price ceiling you must compete with.
- Only listings observed within the last 10 minutes participate. A failed collector cycle cannot
  create opportunities from stale rows.
- Opportunities additionally require at least **3 comparable sales**, even when the user enables
  `low` confidence. Single-comparable listings are explanation-only.
- The API's default `min_confidence` is **med**; `low` is opt-in and includes flagged, experimental
  estimates.

This guard is intentionally conservative. It fixes the common failure where one 200M sale makes a
120M listing look like a 70M profit while the active market sits much lower.

The score is deliberately explainable: every component can be shown to the player. Similarity is
not a learned model, and the weights are a v1 prior to be revisited with replay data.

## Recency weighting

Each comparable receives:

```
recency = 0.5 ** (age_hours / 72)
weight  = similarity ** 2 * recency
```

`similarity ** 2` favors exact matches; the 72-hour half-life keeps week-old sales relevant while
tracking market moves. Low (`p25`), median (`p50`), and high (`p75`) resale values are weighted
quantiles. Effective sample size is Kish's:

```
n_eff = (sum(weight) ** 2) / sum(weight ** 2)
```

## Fees

Schedule `2026-11-20`, source: Hypixel SkyBlock Wiki, Auction House → Fees and Taxes. **Docs-only
verification.** Rounding is floored to whole coins; this is an explicit assumption.

BIN listing fee, charged on the **resale listing price** (not the purchase price):

| Resale price | Rate |
| --- | --- |
| 0 – 9,999,999 | 1% |
| 10,000,000 – 100,000,000 | 2% |
| 100,000,001+ | 2.5% |

Collection tax on the same resale price:

```
if price <= 1,000,000: tax = 0
else: tax = min(floor(price * 1%), price - 1,000,000)
```

The cap guarantees the seller nets at least 1,000,000 coins. At 5,600,000 the breakdown is
56,000 listing + 56,000 collection = 112,000 total, netting 5,488,000.

Auction (non-BIN) creation fees are out of scope because v1 only values BIN flips.

## Net profit

```
net(resale) = resale - listing_fee(resale) - collection_tax(resale)
net_profit  = net(resale) - buy_price
margin      = net_profit_median / buy_price
```

Profits are reported at `p25`, median, and `p75`, never as a single number without its range.

## Confidence

| Level | Effective comps | Newest sale | Relative IQR | Average similarity |
| --- | --- | --- | --- | --- |
| High | ≥ 10 | ≤ 24h | ≤ 0.20 | ≥ 0.95 |
| Medium | ≥ 4 | ≤ 72h | ≤ 0.40 | — |
| Low | otherwise | — | — | — |

Relative IQR is `(p75 - p25) / median`. Thresholds are v1 and must be tuned with the replay
harness; they are intentionally conservative.

## Risk flags

| Flag | Rule |
| --- | --- |
| `LOW_VOLUME` | fewer than 3 comparables or effective sample < 4 |
| `PRICE_SPIKE` | newest sale differs from the median by > 3 MAD (or > 10% when MAD is zero) |
| `MANIPULATION` | one buyer appears in 3+ comps, or a seller→buyer pair repeats |
| `STALE_DATA` | newest comparable is older than 48h |
| `WEAK_COMPARABLES` | fewer than 3 exact-hash comps or average similarity < 0.95 |

Flags are surfaced, not hidden. A flagged opportunity can still be valid; the player decides.

## Expected holding time

Median interval between comparable sales, clamped to 1–168 hours. Fewer than two comps falls back
to 72 hours. This is a cadence estimate, not a guarantee.

## Replay harness

```bash
python -m flipperino.valuation replay --output /tmp/replay.json
```

- Replays BIN sales of supported categories that have canonical features.
- The prediction for each target uses only sales strictly before the listing's first observation,
  so the harness never sees the future.
- The realized label is the target's actual BIN sale price.
- Reports MAE, MAPE, range coverage (realized inside low/high), mean bias, and metrics split by
  confidence.

Current limitation: the live database has only minutes of history. Tens of supported BIN sales exist
and every one has a unique feature hash, so there are zero comparable pairs and the harness
correctly reports `evaluated: 0`. The harness is validated against a synthetic series in the test
suite; run it again after the collector has accumulated hours or days of history.

A second limitation is semantic: for BIN, the listing price and the realized sale price are the
same number. The replay therefore evaluates *resale estimation* against the price the market paid,
not a full round-trip flip P&L. Linking a purchase to a later resale requires cross-auction item
tracking, which is out of scope for v1.

## Known limitations

- Auction (bid) sales are excluded.
- No learned model or category-level fallback when an item has no comparables.
- Similarity weights and confidence thresholds are hand-set priors.
- Fee rounding and the exact fee boundaries need in-game verification.
- Cosmetics are partially modeled; kill counters and progression stats are excluded.
