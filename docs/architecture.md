# Architecture

## Purpose

Flipperino detects underpriced Hypixel SkyBlock auction-house listings, explains why they look
underpriced, and ranks them for a human player. The shipping mod is **standalone**: it scans the
public Hypixel API directly and values the active BIN market locally. The FastAPI/PostgreSQL
pipeline in `/backend` is optional and retained for historical valuation and replay experiments.

## Components

| Component | Responsibility | State |
| --- | --- | --- |
| Standalone scanner (mod) | Concurrent Hypixel page fetch, local NBT parsing, active-BIN valuation, alerts/UI | 1.0.0 |
| Backend collector | Optional: poll active + ended feeds, diff snapshots | done |
| Backend normalizer | Optional: canonical Python features and feature hashes | done |
| Backend storage | Optional: PostgreSQL auctions, sales, features, valuations, alerts | done |
| Backend valuation + API | Optional: sold comps, replay harness, ranking, WS/REST | done |
| Mod UI | Config, flip list, explanation, watchlist, journal, HUD | done |

## Standalone data flow (default)

1. The mod fetches all active-auction pages concurrently (`/v2/skyblock/auctions`), then page 0 every
   5 seconds for new BINs.
2. Local NBT decoding extracts `ExtraAttributes` and builds a canonical feature hash. Decoded
   features are cached by auction id, so steady-state scans only parse new ids.
3. The active market groups listings by feature hash. The cheapest listing is valued against the
   next-cheapest identical BIN, with listing and collection fees applied.
4. Filters, confidence, and risk flags are applied client-side; results feed chat alerts, the flip
   list, explanations, and the journal.
5. All player actions remain manual. Alert/Open controls run only `/viewauction <id>`.

## Optional backend data flow

1. Backend collector fetches the paginated active snapshot and the recently-ended feed.
2. Snapshot diffing classifies entries as new, still active, sold, or expired. Raw JSON is retained.
3. Backend normalizer decodes `item_bytes` into canonical Python features/hash.
4. Backend valuation uses sold comparables, recency weighting, live market ceilings, confidence, and
   risk flags; the API/replay tooling is used for historical analysis.
5. The optional WebSocket/REST feed can serve a mod in backend mode; the standalone jar does not
   require it.

## Collector (Milestone 2)

One cycle is sequential: fetch all pages, fetch the ended feed, load previously active auctions,
diff, persist, then record the run summary. Cycles never overlap.

- **Pagination:** page 0 establishes `totalPages`; later pages are fetched with a configurable
  delay (200 ms default). Duplicate ids across page boundaries are collapsed.
- **Completeness:** a snapshot with fewer fetched pages than `totalPages` is rejected before
  persistence, so a capped debug run cannot expire the rest of the market.
- **Classification:** new = present now, absent before. Active = present in both. Sold = absent now
  but present in the ended feed with a buyer and a positive price. Expired = everything else that
  disappeared, including ended-without-buyer and early removals. `expired_early` counts removals
  whose recorded end time is still in the future.
- **Unknown sales:** ended entries we never saw active are counted but not stored, because we lack
  item metadata for them.
- **Idempotency:** a sale row is unique per auction id; re-applying a diff cannot duplicate it.
- **Pacing:** 429 and 5xx responses back off with jitter, honoring `Retry-After` and
  `RateLimit-Reset`. Each request reads `RateLimit-Remaining`.
- **Cadence:** cycles are scheduled start-to-start (55s default), not “wait after the work”. The
  ended-auction feed only covers 60 seconds, so waiting a full interval after a ~22s cycle would
  miss sales.
- **Raw retention:** every auction row keeps the original JSON alongside typed columns.

Tables added in Milestone 2: `auctions`, `sales`, `snapshot_runs`. Milestone 3 adds
`item_features`; Milestone 4 adds `valuations`; Milestone 5 adds `alerts`. Migrations are additive.

## Normalizer (Milestone 3)

The normalizer runs independently of the fetch cycle and processes a bounded batch of auctions that
lack a current-version feature row.

- Supported categories: pets, dungeon weapons, drills, mining armor, foraging tools and armor,
  fishing gear, and accessories. Dungeon armor was removed. Everything else is stored as
  `UNKNOWN` to mark it processed.
- `item_bytes` is base64 → gzip → NBT; `ExtraAttributes` supplies ids, enchants, stars, reforges,
  gems, scrolls, pet info, and attributes. Display names are used only for pet level.
- The feature hash is SHA-256 over versioned canonical JSON, truncated to 32 hex characters.
  Presentation fields, NBT uuids/timestamps, and progress counters are excluded.
- `item_features` has a unique `auction_id` and a `(feature_hash, normalizer_version)` index. A
  version bump makes every auction pending again and rewrites rows in place.
- Decode or parse failures become `UNKNOWN` rows with an error message, so one bad payload cannot
  stop a batch or be retried forever.

Details and the field list are in [normalizer.md](normalizer.md).

## Valuation (Milestone 4)

- **Comparables:** BIN sales of the same item id, sold before the valuation time, inside a 168-hour
  window. Similarity is a weighted score over stars, enchants, reforge, tier, gems, scrolls,
  attributes, quality, and cosmetics; pets gate on pet type and score level/held item/candy. The
  threshold is 0.80 and the best 50 comps are used.
- **Active-market guard:** the target must be the cheapest fresh identical BIN, and the resale
  estimate is capped at the next-cheapest identical active BIN. Opportunities require at least 3
  comparables; single-comp listings are explanation-only. API default confidence is `med`.
- **Recency:** `0.5 ** (age_hours / 72)` multiplies `similarity ** 2`. Weighted p25/p50/p75 form
  the resale range; Kish's effective sample size feeds confidence.
- **Fees:** a dated, config-driven schedule in `valuation/fees.py`. Listing fees are charged on the
  resale price; collection tax is capped so the seller nets at least 1M. The current schedule is
  docs-only verified, and every explanation says so.
- **Confidence and risk:** fixed v1 rubrics, not learned weights. Flags cover low volume, price
  spikes, buyer concentration/repeated pairs, stale data, and weak comparables.
- **Replay:** uses only sales before a target listing was first observed, then compares predicted
  resale to the realized BIN price and reports MAE/MAPE/coverage per confidence bucket.

`valuations` stores the latest valuation per auction, keyed by `auction_id`, with the model version,
fee schedule date, range, net profit, confidence, risk flags, and reasoning. Full details are in
[valuation.md](valuation.md).

## Ranking and API (Milestone 5)

- **Candidate selection:** active BIN listings in supported categories with a missing, stale
  (10-minute TTL), or repriced valuation. The loop values up to 2000 per cycle, ending soonest
  first, and stores no-estimate valuations too so dead candidates are not retried every cycle.
- **Filters:** min profit, min margin, min confidence, max price, purse, categories, blacklist, and
  whitelist. Purse and max price are hard caps; blacklist/whitelist match item ids.
- **Ordering:** net profit, margin, expected holding time, then confidence. Alerts are persisted for
  the top 500; the WebSocket publishes the top 200.
- **`alerts`:** one row per auction, preserving `first_seen_at`, refreshing payload/metrics, and
  marking rows inactive when they leave the ranked set.
- **REST:** `/opportunities`, `/items/{item_id}/history`, `/valuations/{auction_id}`.
- **WebSocket:** `/ws/opportunities` sends a filtered snapshot on connect, then opportunity frames
  and 20-second heartbeats. Queue backpressure drops the oldest frame for slow clients.

The hub is in-process, so the API must run as a single worker for the MVP. A multi-worker deployment
would need a shared bus such as PostgreSQL LISTEN/NOTIFY. Details and examples are in
[api.md](api.md).

## Mod and standalone scanner

- **Network/UI separation:** `market/` contains HTTP, NBT parsing, feature hashing, active-market
  valuation, and the scan loop; `alert/` is pure policy/formatting; `ui/` is the only package that
  touches Minecraft screens/chat/HUD.
- **Threading:** scan callbacks are marshalled onto the Minecraft client thread before chat or HUD
  code runs. A dedicated daemon scheduler handles HTTP/page parsing and parallel page fetches.
- **Cadence:** concurrent full snapshot every 60s; page-0 poll every 5s; NBT decode only for unseen
  auction ids. The public API cache (~60s) is the latency floor.
- **Alerts:** first scan primes dedupe; later new ids are deduped for 30 minutes, subject to
  cooldown and per-minute caps, and suppressed by DND. A click runs only `/viewauction <id>`.
- **Commands:** all UI entry points are client slash commands (`/flipperino …`); no keybinds are
  registered. See [commands.md](commands.md).
- **Config:** `config/flipperino.json`, edited by `/flipperino settings`, with full scan and fast
  poll cadence, filters, alert settings, and HUD position.
- **Watchlist/journal:** client-local JSON files, manually maintained.

The optional backend retains the sold-comparables/replay/WS/REST stack for development. Details are
in [mod.md](mod.md) and [journal.md](journal.md).

## Operations and retention (Milestone 9)

- `/readyz` verifies the database; `/healthz` remains process liveness. Compose and CI use readiness.
- Request logging records method, path, status, and duration. WS connect/disconnect and pipeline
  cycles are logged; health checks stay at `DEBUG`.
- Daily cleanup removes sales, inactive auctions, feature/valuation/alert rows, and snapshot runs
  older than `FLIPPERINO_RETENTION_DAYS` (default 30). Active listings are never removed.
- The maintenance CLI (`python -m flipperino.maintenance`) runs cleanup on demand.
- Path/query inputs are bounded, and WS backpressure drops the oldest queued frame.
- Single-worker deployment is documented; scaling needs a shared bus.

Runbooks, environment variables, backups, and the release checklist are in
[operations.md](operations.md).

Known limitation: the repository loads all active auctions each cycle and performs batched updates.
A full cycle was measured at ~22 seconds for ~40.5k auctions (41 pages) against the live API, well
inside the 60-second cadence. Freshness is refreshed with one bulk update, and only auctions whose
bid, end time, or BIN flag changed are rewritten with their raw JSON. If volume grows, the next step
is a PostgreSQL upsert.

## Contracts

`/shared/schemas` is the source of truth for wire formats. Contracts are versioned with the repo;
`modelVersion` in a valuation explanation identifies the algorithm that produced it. Consumers must
ignore unknown fields only if a schema explicitly allows it — all current schemas set
`additionalProperties: false` to surface drift early.

## Version pins

| Piece | Version | Reason |
| --- | --- | --- |
| Minecraft | 26.2 | SkyBlock supports the latest two drops (26.2, 26.3); 26.2 is the conservative choice |
| Fabric Loader | 0.20.1 | Current stable loader for 26.2 |
| Fabric API | 0.161.0+26.2 | Latest build for 26.2 |
| Loom | 1.19.4 | Stable plugin line for 26.x |
| Java (mod) | 25 | Required by Minecraft 26.x |
| Python | 3.12 | Backend runtime, pinned in Docker and CI |
| PostgreSQL | 17 | Stable major with a maintained Alpine image |
| Alembic | 1.x | Schema migrations, verified with `alembic check` in dev |
| nbtlib | 2.x | Pure-Python NBT decoding for `item_bytes` |

Yarn mappings do not exist for 26.x, so the mod uses Mojang official mappings. Expect mojmap class
names (`Minecraft`, `GuiGraphics`) rather than Yarn names in mod code.

## Design decisions and trade-offs

- **Standalone scanner.** Direct public API access, local NBT/feature parsing, and active-BIN
  valuation. The mod works without any service or key; the API’s ~60s cache is the freshness floor.
- **Optional backend.** Sold-history comparables, replay, and WS/REST feeds remain available for
  development and advanced deployments. It is not required to install or use the mod.
- **Store raw plus normalized data.** Retaining raw auction JSON makes normalizer fixes and replay
  possible; it costs storage and requires a retention policy later.
- **Feature hash over display name.** Hash stability matters more than human readability, because
  comparables must match on actual item properties. Hash inputs will be versioned when the
  normalizer changes.
- **Poll + diff over event streams.** Hypixel has no push feed for new auctions; polling is the only
  compliant option. The collector must tolerate the API's cache window rather than fight it.
- **Client-only mod.** No server component means no world state assumptions and no gameplay
  automation surface. The mod is a data viewer.

## Trust boundaries

- Hypixel API → backend: untrusted JSON. Validate shape, tolerate missing fields, never evaluate
  data as code.
- Backend → mod: untrusted network input. The mod validates frames against the shared schemas,
  bounds allocations, and fails closed (show "disconnected", stop alerting).
- Mod → game: one-way display. No outbound game actions other than the user-initiated
  `/viewauction` command.

## Failure modes to handle in later milestones

- API cache staleness and 429 responses (collector backoff).
- Snapshot pages changing mid-poll (treat as one logical snapshot; reconcile by auction id).
- Item renames and new NBT shapes (normalizer fallback to `UNKNOWN`, exclude from valuation).
- Clock skew between Hypixel timestamps and local time (store UTC, tolerate drift).
- WebSocket disconnects (exponential backoff with jitter, resubscribe with last sequence).
- Purse changes mid-session (rank using the latest reported purse, never assume).

## Non-goals

- Any form of automated buying, bidding, claiming, listing, or input.
- Reading game memory or network traffic to shortcut the public API.
- Multi-account or macro support.
