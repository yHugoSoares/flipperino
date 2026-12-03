# Changelog

All notable changes to this project are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the project uses milestone versions.

## [1.2.0] - 2026-12-03

### Added — advanced filters

- Added `config/flipperino-filters.json`, compatible with the shared flip-filter template.
- Filter fields: `whitelist`, `blacklist`, `minProfit`, `minProfitPercent`, `minVolume`,
  `maxCost`, `lbin`, `blockHighCompetition`, and `finders`.
- Chat options: `justProfit`, `soundOnFlip`, `shortNumbers`, `blockTenSecMsg`, `format`, `chat`,
  and `countdown`.
- Visibility controls for cost, estimated profit, lowest/second-lowest BIN, median price, seller,
  volume, extra info field count, profit percent, the open button, and links.
- `/flipperino filters` prints the filter file; `/flipperino reload` reloads both config files.
- The Settings screen now edits the common filter thresholds and writes them to the filter file.
- Chat alerts include seller, volume, second-lowest BIN, and median price when enabled.
- The filter file is seeded from the general Settings values on first launch.

## [1.1.0] - 2026-11-22

### Added — automatic journal

- Journal now mirrors Hypixel purchase and sale chat automatically (`autoJournal`, default on).
  It parses `You purchased …`, `You sold …`, `Your auction of … sold …`, and auction wins, matches
  them to the current opportunity list when possible, and otherwise records a bare entry.
  It only reads chat: no buying, selling, clicking, or container interaction.
- Added a Settings → General toggle for automatic journal tracking.
- Added the project icon and `contact` links to `fabric.mod.json`.

### Changed — chat-only interface

- Removed the flip board and watchlist screens. Deals are delivered as chat alerts only.
- `/flipperino` now prints the command list; `/flipperino list` prints the current deals in chat.
- The menu is now three tabs: Journal, Settings, and Status.
- `/flipperino why <auctionId>` still opens the full valuation explanation panel.

### Fixed — UI feedback

- Screen backgrounds now draw **before** the widget pass. Previously the panel painted over every
  tab, text field, section button, and action button, which made tabs look dim and hid the chat
  style control entirely.
- Brighter tab bar with a gold underline on the active tab; navigation targets audited
  (Journal/Settings/Status).
- Restored the `chatDetail` setting with **Detailed**, **Normal**, and **Simplified** chat cards in
  Settings → Alerts.
- Fixed the comparable row showing a raw `%s` label and the resale/net ranges not being ordered
  (high below median).
- Clarified the comparable summary as “N in Xh”.

### Changed — HUD and journal

- Added a top-right HUD status pill and a stack of up to three dismissible toasts with auto-expiry.
  HUD scale, drag position, and a colorblind palette are configurable.
- Added a Status tab with connection state, freshness, counts, backend URL, last error, and the
  measured HUD frame cost.
- Journal gained a per-category summary and CSV export to `config/flipperino-journal.csv`.
- All new strings live in `assets/flipperino/lang/en_us.json`; config now persists the backend URL,
  toast settings, HUD scale, colorblind flag, and sort key.
- Measured HUD cost: 0.090 ms average / 0.495 ms p99 over 600 frames.

### Security — hardening audit

- Auction ids are validated at every trust boundary (API pages, ended feed, backend envelopes,
  local JSON files) before they can reach a chat or client command. This closes a command-injection
  path where a hostile feed could embed spaces, newlines, or path characters in an id.
- Mod HTTP responses are size-capped and NBT decoding uses a bounded `NbtAccounter`; a gzip bomb or
  oversized payload can no longer exhaust the client heap.
- Backend NBT decoding caps encoded, decoded, and decompressed sizes and rejects gzip bombs.
- Backend requests must pass a Host allowlist (DNS-rebinding protection) and WebSocket connections
  are origin-checked, connection-limited, and bounded in client message size.
- Query filter lists are length-bounded before ranking work starts.
- API responses send `nosniff`, frame-denial, no-referrer, and no-store headers.
- Gradle wrapper restored to the official 9.8.2 artifact with a pinned distribution checksum.
- CI now fails if RAT-style APIs (process execution, reflection loaders, session/token access,
  environment reads) or unexpected network destinations appear in the mod source.
- GitHub Actions are pinned to commit SHAs and Dependabot tracks actions, pip, and Gradle updates.

## [1.0.0] - 2026-11-21

### Added — Standalone 1.0.0

- **No Docker/backend required for the mod.** The client now scans the public Hypixel auction API
  directly, decodes `item_bytes` locally with Minecraft NBT, hashes canonical features, and values
  the active BIN market.
- Full snapshot every 60s with concurrent page fetches; page-0 fast poll every 5s; NBT decoded only
  for unseen auction ids.
- Active-market valuation: cheapest identical BIN vs next-cheapest, with listing/collection fees,
  confidence and risk flags. No stale sold-comp can inflate a listing.
- Slash-command UI replaces keybinds: `/flipperino list`, `settings`, `journal`, `status`, `scan`,
  `watch`, `unwatch`, `dnd`, `help`.
- Config simplified to filters, alerts, scan cadence, HUD, and limits; no server URL in the file.
- Hypixel API key is never used by the mod; the optional backend now sends it server-side when
  configured.
- Mod tests for local NBT parsing, feature hashing, active-gap valuation, page parsing, alerts,
  config, journal, and UI models (71 tests).
- Pet market comparisons group by type + tier + level, ignoring held items and candy. This removes
  false positives such as a 41M Lvl 100 Flying Fish with a souvenir versus a 41.96M no-held copy.
- Added local sold history from the public ended-auction feed (`flipperino-sales.json`). Resale is
  capped by both the next active BIN and recency-weighted sold comps.
- Restored single-listing flips for tightly priced item families (>=10 active, IQR/median <= 0.35)
  so liquid items with no identical competitor are not ignored. Wide variants such as Hyperion are
  excluded, gaps above 4x are rejected, and a 1% relist undercut is applied.

### Changed — market coverage

- Removed `DUNGEON_ARMOR` (Skeleton Master/Lord, Shadow Assassin, Adaptive, Wither sets, and the
  rest). Those items are now unknown and never valued.
- Added `DRILL`, `MINING_ARMOR`, `FORAGING_TOOL`, `FORAGING_ARMOR`, `FISHING`, and `ACCESSORY`.
  Classification uses the item id first and the display name as a fallback for opaque ids.
- Drill engines are excluded from `DRILL`; accessories are matched before mining-armor prefixes.
- Bumped the normalizer to version 2 and re-normalized 105,909 auctions.
- Collector sales now resolve `item_id` from auction features, enabling family-level velocity.
- Added `backend/scripts/market_report.sql` and `docs/market-report.md` with realized spreads and
  per-family margin guidance from the headless collector.

### Changed — chat alert

- Chat alerts are now one line: item, compact buy price, resale estimate, post-fee profit and
  margin, a colored confidence label, and `[View]`.
- The full breakdown moved to the hover tooltip: exact prices, resale range, net profit range,
  fee split, confidence, data age, time left, plain-language warnings, and a “not guaranteed”
  disclaimer.
- All new strings go through `assets/flipperino/lang/en_us.json`.
- Alerts are suppressed while the scanner is disconnected and when the valuation is older than
  180 seconds.
- Removed the unused `chatDetail` setting and its Settings control.

### Changed — interface

- Redesigned every screen around a shared palette and flat colored buttons. The flip board is now a
  menu with a left rail (Flips, Watched, Journal, Settings, Help), confidence bars, zebra rows and
  a per-row watch toggle.
- Settings is sectioned into General, Filters, Alerts and Display instead of one long form.
- Chat alerts use a gold `»` prefix and clickable actions. Added a `chatDetail` setting with
  `detailed` (three lines, `[Open] [Why] [Watch]`), `normal` (two lines, `[Open]`), and
  `simplified` (one line, `[Open]`).
- Added `/flipperino why <auctionId>` to open the valuation breakdown from chat.
- Every flip row now has a green OPEN button that runs `/flipperino open <id>` after the local
  active check.
- Added rendered previews in `docs/ui.md` and `docs/ui/render.py`.

### Fixed — market data integrity

- Collector no longer crashes on an auction that reappears after being marked expired; it updates
  the existing row instead of inserting a duplicate primary key. This also restores fresh market
  data after a failed cycle.
- Rankings now require the target to be the cheapest **fresh** identical active BIN, and the resale
  estimate is capped at the next-cheapest identical active BIN. A 200M comp can no longer make a
  120M listing look like a 70M profit while the live market is lower.
- Opportunities require at least 3 comparable sales. Single-comparable listings are available in
  explanations but never ranked or alerted.
- API `min_confidence` defaults to `med`; `low` is explicitly opt-in.
- Stale active listings (not observed in 10 minutes) are excluded from valuation and ranking.
- Added migration `0005_market_ceiling` and `market_ceiling` on valuations.

## [0.9.0] - 2026-11-21

### Added — Milestone 9: hardening and operations

- Retention cleanup service and daily loop: deletes old sales, inactive auctions, their feature/
  valuation/alert rows, and snapshot runs; active listings are never deleted. Configurable via
  `FLIPPERINO_RETENTION_DAYS` and `FLIPPERINO_CLEANUP_INTERVAL_HOURS`.
- Maintenance CLI (`python -m flipperino.maintenance --days N`).
- `/readyz` database readiness endpoint; Compose and CI health checks use it.
- Application request logging (method/path/status/duration) with health checks at `DEBUG`; WS
  connect/disconnect and pipeline summaries logged. No player identifiers or secrets.
- Bounded item/auction path parameters; existing filters/limits remain validated.
- WS heartbeat integration test with a shortened interval; backpressure tests retained.
- Operational runbook: deployment, single-worker constraint, env table, migrations, retention,
  backups, security/TLS, troubleshooting, and release checklist.
- Version alignment: backend and mod at `0.9.0`.

### Added — Milestone 8: trade journal and realized-profit stats

- Manual journal: “Log buy” in the explanation panel, price-gated “Mark sold” in the entry screen.
  No chat scraping, packet inspection, or purchase detection.
- `config/flipperino-journal.json` persistence with malformed-file fallback and duplicate-auction
  protection.
- Journal screen (F10): All/Open/Sold filter, newest-first list, open invested, realized profit, ROI,
  win rate, average hold, and mean absolute estimate error.
- Entry screen: gross sale price, “Use est”, Mark sold, Delete; fee-adjusted realized revenue and
  profit, estimate error, and hold time.
- Dated fee mirror (`TradeFees`) matching the backend schedule, with boundary tests.
- Pure `JournalStats` aggregation with tests for open/sold totals, ROI, win rate, hold time, MAE,
  and bias (50 mod tests total).
- Journal keybind F10 and language entries.

### Added — Milestone 7: config GUI, flip list, explanation panel

- Vanilla-screen settings GUI (F9): server URL, filters, purse/caps, confidence toggles, alert
  sound/DND, cooldown/rate, HUD position, category toggles, Save/Cancel/Reset. Save restarts the feed
  with the new URL/filters.
- Sortable flip list (F8) with profit/margin/confidence/ending sort, watchlist filter, REST refresh,
  settings, and row drill-down. Compact layout drops non-essential columns on narrow windows.
- Explanation panel: asynchronous `/valuations/{id}` fetch showing buy price, resale range, fee
  breakdown, net profit, comparables, confidence, expected hold, warnings, and wrapped reasoning.
- Watchlist persisted in its own `config/flipperino-watchlist.json`, toggled from rows or the
  explanation panel.
- Async `RestClient` deriving HTTP(S) from the WebSocket URL, with opportunity refresh and
  explanation parsing; all callbacks marshalled to the client thread.
- Feed `restart()` with connection generations, so saving settings cannot be undone by callbacks
  from the previous socket.
- Tests for sorting/filtering, opportunity store versioning, watchlist persistence, REST base URL,
  and explanation/opportunity parsing (43 mod tests total).
- Live REST smoke test: 100 opportunities parsed with low filters, and a valuation explanation
  parsed with its low-confidence warning flags.

### Added — Milestone 6: mod WebSocket client, HUD, and chat alerts

- `config/flipperino.json` with validated filters, purse/caps, alert sound, cooldown, rate cap, DND,
  and HUD position. Invalid values fall back safely; malformed files do not crash startup.
- WebSocket client on `java.net.http.WebSocket`: filtered URL, fragmented-frame handling, envelope
  parsing, 1s→60s exponential backoff with jitter, status transitions, and malformed-frame
  isolation.
- Network callbacks are marshalled onto the Minecraft client thread; `feed`/`alert` packages stay
  free of Minecraft imports and are unit-tested.
- Chat alerts with a click event that runs only `/viewauction <id>`; snapshot priming, 30-minute
  dedupe, cooldown, per-minute cap, DND, and optional ping.
- Top-left HUD connection indicator using Fabric's `HudElementRegistry`/`HudElement` API.
- Config manager exposes a mutable object and `save()` for the Milestone 7 GUI.
- Tests for filter URL encoding, envelope parsing, reconnect backoff/jitter, alert policy, formatter,
  config normalization, and a failed-connection backoff state machine (33 mod tests total).
- Live smoke test of the compiled Java client against the running backend: `CONNECTING` →
  `CONNECTED` → 41-opportunity snapshot → `STOPPED`.

### Added — Milestone 5: opportunity ranking, REST, and WebSocket feed

- Ranking service: values only new, stale (10-minute TTL), or repriced BIN candidates, capped at
  2000 per cycle and ordered by ending soonest. No-estimate valuations are stored too, preventing
  dead candidates from being re-valued every cycle.
- Filters: min profit, min margin, min confidence, max price, purse (hard cap), categories,
  blacklist, whitelist, limit. Ordering by net profit, margin, hold time, then confidence.
- `alerts` table + Alembic `0004_alerts`, unique per auction, preserving first-seen time, refreshing
  payloads, and marking dropped opportunities inactive.
- REST: `/opportunities`, `/items/{item_id}/history`, `/valuations/{auction_id}`. Responses validate
  against the shared schemas.
- WebSocket `/ws/opportunities`: filtered snapshot on connect, opportunity frames, 20-second
  heartbeats, `ping` support, error frames, and drop-oldest backpressure.
- In-process `OpportunityHub` with per-subscriber filters; ranking publishes the top 200.
- Runtime wiring starts collector, normalizer, and ranking together when the pipeline is enabled;
  REST/WS still serve cached data when the collector is off.
- Tests for filters/ranking, hub fan-out/backpressure, opportunity repository queries, alerts,
  history/explanation contracts, REST endpoints, WebSocket snapshot/filters, and a full
  refresh pipeline (98 backend tests total).
- Live validation: 47 ranked opportunities served, all REST payloads passing their shared schemas;
  low-confidence outliers remain visible with explicit risk flags.

### Added — Milestone 4: valuation v1, fees, and replay

- Dated, config-driven fee schedule (`valuation/fees.py`): BIN listing tiers (1% / 2% / 2.5%),
  collection tax above 1M with the 1M-net cap, floor rounding, boundary tests, and an explicit
  `in_game_verified = false` flag plus source string.
- Fee math is charged on the **resale** price, not the purchase price, and every valuation reports
  the fee breakdown it used.
- Similarity-based comparable selection: same item id/category, BIN only, 168-hour window,
  weighted feature score (0.80 threshold), top 50, exact-hash count retained.
- Recency weighting (`0.5 ** (age/72)`), weighted p25/p50/p75 resale range, Kish effective sample
  size, and confidence/risk rubrics with explainable reasons.
- Risk flags: low volume, price spike (MAD-based), manipulation (buyer concentration/repeated
  pairs), stale data, weak comparables.
- `valuations` table + Alembic `0003_valuations`, unique per auction, storing model version, fee
  schedule date, range, net profit, confidence, flags, and reasoning.
- Valuation CLI: `value`, `replay`, and `fees` subcommands; JSON output and optional persistence.
- Replay harness without lookahead: predictions use only sales before the target listing's first
  observation, then compare to the realized BIN price and report MAE, MAPE, range coverage, bias,
  and per-confidence metrics.
- Tests for fee boundaries, similarity behavior, engine ranges/flags/confidence, repository
  filters and upserts, and replay metrics (78 backend tests total).
- Fixed collector scheduling to run start-to-start (55s default). Waiting 60s after a ~22s cycle
  made the ended-feed gap ~82s against a 60s feed window, silently missing sales.

### Added — Milestone 3: normalizer, feature hashing, item_features

- NBT pipeline: base64 → gzip → NBT with `nbtlib`, tolerant of plain-NBT fallback and malformed
  payloads. `ExtraAttributes`, display name, and lore are decoded; color codes are stripped.
- Canonical features for pets, dungeon weapons, and dungeon armor: id, tier, reforge, stars,
  dungeon item level, enchantments, hot potato count, recombobulation, gems, scrolls, power scroll,
  Art of War, Etherwarp, tuning, stats book, attributes, dungeon quality, skin/dye/shiny, and pet
  type/tier/level/held item/candy.
- Versioned SHA-256 feature hash over sorted canonical JSON. Presentation fields, NBT uuids,
  timestamps, and progress counters are excluded so identical items group together.
- `item_features` table with unique `auction_id`, item id, category, and
  `(feature_hash, normalizer_version)` index; Alembic `0002_item_features`.
- Normalizer service, background loop, and CLI (`--dry-run`, `--limit`, `--all`); failures become
  `UNKNOWN` rows with an error instead of stopping a batch.
- Enchanted books replaced by dungeon armor: books are Bazaar-only and zero appeared in 40,812 live
  auctions. Shared category enum and fixtures updated.
- Backfill measured on live data: 40,812 auctions in 10.4s with 0 failures; 4,590 pets, 618 dungeon
  weapons, 2,161 dungeon armor, 33,443 unknown; 490 distinct weapon hashes and 1,644 armor hashes.
- Tests for NBT decoding, real-item parsing, hash determinism/sensitivity, pending/version
  reprocessing, idempotent storage, and failure isolation (50 backend tests total).

### Added — Milestone 2: collector, snapshot diffing, storage

- Public auction client with paginated snapshots, cross-page deduplication, `Retry-After` /
  `RateLimit-Reset` backoff, and `RateLimit-Remaining` logging.
- Snapshot diffing that classifies auctions as new, active, sold, or expired, validates sales
  against the ended feed (buyer + positive price required), counts unknown sales, and flags early
  removals.
- PostgreSQL tables `auctions`, `sales`, and `snapshot_runs`, created by the first Alembic
  migration; Docker Compose runs migrations on API startup.
- Collector service, background loop (opt-in), and CLI (`python -m flipperino.collector`) with a
  `--dry-run` mode.
- Raw auction JSON retained on every row for replay and parser debugging.
- Guard that refuses to persist an incomplete snapshot (capped page count), preventing false
  expirations.
- Full-cycle measurement: 41 pages / ~40.5k auctions in ~22s against the live API; active-row
  freshness is one bulk update and only changed rows are rewritten.
- Tests for diff rules, HTTP retries/parsing, repository status transitions, idempotent sale
  inserts, and service failure handling (30 backend tests total).

### Added — Milestone 1: scaffold, infra, CI, compliance

- Monorepo layout: `mod/`, `backend/`, `shared/`, `docs/`.
- Fabric mod skeleton for Minecraft 26.2, Loader 0.20.1, Fabric API 0.161.0+26.2, Java 25.
- Client entrypoint that only logs startup; no UI or networking yet.
- `Coins` parser/formatter for SkyBlock amounts, with unit tests.
- FastAPI backend skeleton with `/healthz`, env-driven settings, and a health test.
- JSON Schema contracts for opportunities, filters, valuation explanations, item history, and the
  WebSocket envelope, plus fixture-based contract tests.
- PostgreSQL 17 + API services in `docker-compose.yml`, with health checks and `.env`-only secrets.
- GitHub Actions CI: mod build, backend lint/type-check/tests, and a Compose smoke test.
- `docs/architecture.md`, `docs/valuation.md`, and `docs/rules-compliance.md`.
- README design-boundary section covering the no-automation rule.

### Security

- No credentials in the repository; `.env.example` contains placeholders only.
