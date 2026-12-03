# Mod

Standalone Fabric client mod for Minecraft 26.2 (Java 25). It scans the public Hypixel auction API
directly, decodes item NBT locally, values the active BIN market, and alerts on new flips in chat.
No Docker, backend, database, or API key is required.

## Install

Download from [Modrinth](https://modrinth.com/project/VSl8k6gZ) or build locally.

1. Install Minecraft 26.2 with Fabric Loader 0.20.1 and Fabric API 0.161.0+26.2.
2. Build with `cd mod && ./gradlew build`.
3. Put `mod/build/libs/flipperino-1.2.0.jar` in the instance `mods/` folder.
4. Launch, join a world, and run `/flipperino`.

Requirements: Java 25. The mod is client-side only.

## Commands

No keybinds are registered. Use:

```
/flipperino
/flipperino list
/flipperino settings
/flipperino journal
/flipperino status
/flipperino scan
/flipperino filters
/flipperino reload
/flipperino why <auctionId>
/flipperino open <auctionId>
/flipperino watch <auctionId>
/flipperino unwatch <auctionId>
/flipperino dnd
/flipperino help
```

See [commands.md](commands.md).

## Configuration

`config/flipperino.json` is created on first launch. The settings screen edits a draft and applies
it on Save.

```json
{
  "minProfit": 500000,
  "minMargin": 0.1,
  "minConfidence": "med",
  "maxPrice": 0,
  "purse": 0,
  "categories": [],
  "blacklist": [],
  "whitelist": [],
  "alertsEnabled": true,
  "alertSound": true,
  "doNotDisturb": false,
  "alertCooldownSeconds": 15,
  "maxAlertsPerMinute": 6,
  "scanIntervalSeconds": 60,
  "fastPollSeconds": 5,
  "showHud": true,
  "hudX": 4,
  "hudY": 4
}
```

`0` means “no cap” for `maxPrice` and `purse`; when both are set, the lower wins.

Advanced filters, alert visibility, and chat formatting live in
`config/flipperino-filters.json`. See [filters.md](filters.md). Run `/flipperino reload` after editing
any config file by hand.

| Setting | Meaning |
| --- | --- |
| `minProfit` | Minimum expected net profit in coins |
| `minMargin` | Minimum net margin (0–1) |
| `minConfidence` | `low`, `med`, or `high`; keep `med` for reliability |
| `maxPrice` / `purse` | Buy-price caps |
| `categories` | `PET`, `DUNGEON_WEAPON`, `DRILL`, `MINING_ARMOR`, `FORAGING_TOOL`, `FORAGING_ARMOR`, `FISHING`, `ACCESSORY`; empty means all |
| `blacklist` / `whitelist` | Item ids; whitelist is exclusive when non-empty |
| `alertsEnabled` / `alertSound` / `doNotDisturb` | Chat alert behavior |
| `alertCooldownSeconds` / `maxAlertsPerMinute` | Alert spacing and rate cap |
| `scanIntervalSeconds` | Full market scan cadence (default 60) |
| `fastPollSeconds` | Page-0 poll cadence (default 5, min 3) |
| `showHud` / `hudX` / `hudY` | Connection/status indicator |

Values are normalized on load: invalid confidence falls back to `med`, negative numbers clamp,
item ids are uppercased and deduplicated.

## Scanner behavior

- **Full scan:** fetches all active auction pages concurrently; default every 60 seconds. This is
  aligned with Hypixel’s auction API cache.
- **Fast poll:** fetches the newest page every 5 seconds to catch new BINs between full scans.
- **NBT cache:** `item_bytes` is decoded only for auction ids not seen before; established listings
  are reused from memory.
- **Feature hash:** item id, tier, pet identity/level/held item/candy, reforge, stars, enchants,
  scrolls, gems, attributes, and serialized/cosmetic fields.
- **Pet market key:** pets are grouped for market comparison by `type + tier + level`; held items
  and candy do not isolate a cohort. A 41M pet with a souvenir is therefore compared with the
  41.96M no-held copy in the same market.
- **Valuation:** for each exact variant, resale is the cheapest of the next active BIN, the local
  recency-weighted sold median, and the sold median of the same item family when that family is
  tightly priced. A 1% undercut models relisting below the competition; fees follow.
- **Single-listing flips:** a variant with no identical competitor is considered only when its
  item family has at least 10 active listings and an interquartile spread of at most 0.35 of the
  family median. Wide families (Hyperion clean vs maxed) are excluded.
- **Guardrail:** any gap above 4x the buy price is rejected as a broken listing or a variant the
  feature hash missed.
- **Sold history:** every ended BIN sale whose listing was previously seen is stored in
  `config/flipperino-sales.json` and supports the anchor. It is not a hard gate.
- **Confidence:** `high` requires 3+ exact-variant sold comps, 5+ active listings, a 5% post-fee
  margin, a sale in the last 48h, and relative sold-price IQR <= 0.30. `med` requires 3+ active
  listings, or 2+ active with 10+ family listings, or a single listing with 15+ family listings
  and 2+ family sales. Otherwise `low`.
- **Risk flags:** `SINGLE_COMPETITOR`, `THIN_COMPETITORS`, `LOW_LIQUIDITY`, `NO_SOLD_HISTORY`,
  `STALE_DATA`, and `PRICE_SPIKE` when sold prices are highly dispersed.

The public API is cached by Hypixel. Scanning faster cannot beat that cache; an API key raises
request quota, not data freshness. The mod does not use or ship an API key.

## Screens

See [`docs/ui.md`](ui.md) for rendered previews of every screen.

- **Chat-only deal feed:** new listings are delivered as chat alerts. `/flipperino list` prints
  the current snapshot without opening a window.
- **Menu shell:** three top tabs (Journal, Settings, Status) share one dark panel palette, flat
  colored buttons, and pill-style status/confidence chips.
- **Explanation:** buy/resale/profit cards first, then fees, comparables, hold time, `WHY THIS FLIP`
  reasoning, a `PLAN`, warning pills, and Back/Watch/Log buy/Reload/Open.
- **Settings:** sectioned into General, Filters, Alerts, and Display, with Save/Cancel/Reset pinned
  to the bottom.
- **Chat:** alerts are one line (item, price, estimate, profit, confidence, `[View]`) with the
  full breakdown on hover. `/flipperino help` and `/flipperino status` use the same prefix and
  colors.
- **Journal:** open/sold entries, realized profit after fees, ROI, win rate, hold time, estimate
  error, per-category summary, and CSV export.
- **HUD:** top-right status pill plus up to three dismissible toasts with item, price, resale,
  profit, confidence, and data age. Position, scale, and colorblind palette are configurable.
- **Status:** connection, freshness, counts, scan cadence, backend URL, last error, and measured
  HUD frame cost.

## Alerts

1. The first successful scan primes the seen set; existing opportunities do not flood chat.
2. New opportunities from later scans are deduped by auction id for 30 minutes, subject to the
   cooldown and per-minute cap.
3. Filters are enforced again client-side.
4. `dnd` suppresses alerts and marks those items seen.
5. Clicking an alert runs `/flipperino open <auctionId>`, which checks the local active set and only then runs `/viewauction`; the player still buys manually.

## Files

| File | Contents |
| --- | --- |
| `config/flipperino.json` | Settings |
| `config/flipperino-watchlist.json` | Watched auction ids |
| `config/flipperino-journal.json` | Manually logged trades |
| `config/flipperino-sales.json` | Locally observed ended BIN sales |
| `config/flipperino-filters.json` | Advanced filter and alert-visibility rules |

Malformed files fall back safely.

## Known limits

- Standalone sold history starts empty and grows only while the game is running; it takes time to
  accumulate enough sales for `med`/`high` confidence. `config/flipperino-sales.json` is the
  growing baseline; it is not synced across machines.
- Listings with one active identical competitor produce no opportunity.
- The UI has not been visually inspected in this environment.
- The public API cache (~60s) is the freshness floor.
- The mod is client-local; watchlist and journal do not sync across machines.
