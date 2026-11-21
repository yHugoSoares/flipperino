# Flipperino

Client-side Hypixel SkyBlock flip detection. A Fabric mod shows ranked auction opportunities,
explanations, and a trade journal; a FastAPI backend collects public auction data, values items,
and streams the results. The player performs every in-game action manually.

**Status: Milestone 9 of 9 — hardening, operations, and final docs.**

| Milestone | Scope | State |
| --- | --- | --- |
| 1 | Repo scaffold, Docker Compose, CI, compliance README | Done |
| 2 | Collector + snapshot diffing | Done |
| 3 | Normalizer: pets, dungeon weapons, dungeon armor | Done |
| 4 | Valuation v1 + replay/evaluation harness | Done |
| 5 | WebSocket API + opportunity ranking | Done |
| 6 | Mod skeleton, WebSocket client, chat alerts | Done |
| 7 | Config GUI, flip list, explanation panel | Done |
| 8 | Trade journal + realized-profit stats | Done |
| 9 | Hardening, reconnect tests, docs | Done |

## Design boundary: no gameplay automation

Flipperino is an information tool, not a bot. This is a hard product boundary, not a setting.

- It **never** buys, bids, claims, lists, or re-lists anything for the player.
- It **never** simulates keyboard, mouse, or controller input.
- It **never** sends purchase or inventory packets, and never drives GUI clicks or container
  transactions.
- Alert clicks run exactly one ordinary client command, `/viewauction <id>`, so the player opens
  the auction themselves. The player decides and performs any purchase.
- The mod only displays data: chat lines, HUD elements, and screens. It reads public data through
  the Flipperino backend, never through the game connection.

See [docs/rules-compliance.md](docs/rules-compliance.md) for the full allowed/forbidden matrix and
the audit checklist.

## Architecture

```
Hypixel public API -> Collector -> Normalizer -> PostgreSQL
                                                     |
                                        Valuation + Risk engine
                                                     |
                                           Ranked opportunities
                                                     | WebSocket
                                               Minecraft mod
                             (alerts, flip list, detail panel, journal)
```

The mod never talks to Hypixel directly: the backend owns all API access, caching, rate limiting,
and the API key. The mod talks only to the backend's WebSocket and REST endpoints.

## Layout

```
/mod        Fabric client mod (Minecraft 26.2, Java 25)
/backend    FastAPI app, collector, engine, tests
/shared     JSON Schemas for WebSocket and REST contracts
/docs       architecture, valuation, rules compliance
docker-compose.yml
```

## Quick start

### Backend

```bash
cp .env.example .env          # change POSTGRES_PASSWORD; set FLIPPERINO_API_PORT if 8000 is taken
docker compose up --build
curl "http://127.0.0.1:${FLIPPERINO_API_PORT:-8000}/readyz"
```

Migrations run automatically when the API container starts. The database is not published to the
host; use `docker compose exec db psql -U flipperino -d flipperino` for inspection.

### Collector

The collector is opt-in. It runs inside the API process and polls the public auction endpoints.

```bash
# Inspect a single page without writing anything
docker compose exec api python -m flipperino.collector --dry-run --max-pages 1

# Persist one full cycle
docker compose exec api python -m flipperino.collector

# Keep polling (55s start-to-start by default)
FLIPPERINO_COLLECTOR_ENABLED=true docker compose up -d api
```

Snapshot runs, classified auctions, and detected sales land in `snapshot_runs`, `auctions`, and
`sales`. A sale is only recorded when the ended-auction feed reports both a buyer and a positive
price; ended auctions without a buyer are marked expired. Raw auction JSON is retained per row.
Partial snapshots (capped with `--max-pages`) are refused by the persisting path, because missing
pages would otherwise be misclassified as expired.

### Normalizer

The normalizer decodes `item_bytes` (base64 → gzip → NBT) into canonical features for pets,
dungeon weapons, and dungeon armor, then hashes the price-relevant properties.

```bash
# Show pending work without writing
docker compose exec api python -m flipperino.normalizer --dry-run

# Process one batch, or drain the backlog
docker compose exec api python -m flipperino.normalizer --limit 1000
docker compose exec api python -m flipperino.normalizer --all
```

Every auction gets an `item_features` row; unsupported items are stored as `UNKNOWN` so they are
processed once, and malformed payloads are stored with an error instead of retried forever. When
`FLIPPERINO_COLLECTOR_ENABLED=true`, the normalizer runs alongside the collector. See
[docs/normalizer.md](docs/normalizer.md) for the canonical fields and hashing rules.

### Valuation

```bash
# Fee table for a resale price
docker compose exec api python -m flipperino.valuation fees --price 5600000

# Value one auction (add --store to persist it)
docker compose exec api python -m flipperino.valuation value --auction-id <id>

# Replay historical BIN sales against the engine
docker compose exec api python -m flipperino.valuation replay --output /tmp/replay.json
```

Valuation is BIN-only, uses a 7-day comparable window with a 72-hour recency half-life, applies
dated fees, and emits confidence plus risk flags. The fee table is **docs-verified, not
in-game-verified**; the explanation states this explicitly. See
[docs/valuation.md](docs/valuation.md).

### API

```bash
# Ranked opportunities with filters
curl "http://127.0.0.1:8080/opportunities?min_confidence=med&purse=50000000&limit=20"

# Sold history for one canonical feature set
curl "http://127.0.0.1:8080/items/HYPERION/history?feature_hash=<hash>&days=30"

# Full valuation explanation for one auction
curl "http://127.0.0.1:8080/valuations/<auction-id>"

# Live feed (query parameters match the REST filters)
ws://127.0.0.1:8080/ws/opportunities?min_profit=1000000&min_confidence=med
```

The feed sends a snapshot on connect, then `opportunity` frames and 20-second heartbeats. Ranking
values new or stale candidates, caches results for 10 minutes, persists alerts, and publishes the
top slice. See [docs/api.md](docs/api.md).

Run the backend checks locally:

```bash
cd backend
python3.12 -m venv .venv && source .venv/bin/activate
pip install -e ".[dev]"
ruff check . && mypy . && pytest
```

### Mod

Requires JDK 25. The Gradle wrapper is pinned.

```bash
cd mod
./gradlew build
```

The jar lands in `mod/build/libs/`. Runtime target: Minecraft 26.2, Fabric Loader 0.20.1,
Fabric API 0.161.0+26.2, Java 25.

On first launch the mod writes `config/flipperino.json` and connects to
`ws://127.0.0.1:8000/ws/opportunities`. Start the backend first; if you changed
`FLIPPERINO_API_PORT`, update `serverUrl` in that file or use the in-game settings screen.

Keys (rebindable in vanilla Controls):

- `F8` — flip list: sortable rows, watchlist filter, refresh, settings, click-through details.
- `F9` — settings screen.
- `F10` — trade journal: open/sold entries, realized profit, ROI, win rate, estimate error.

The top-left HUD shows the feed status, and new opportunities produce clickable chat alerts.
Snapshot entries prime the dedupe set and are not re-announced; the flip list shows the current set.
Clicking a row opens the explanation panel with fees, comparable count, confidence, warnings, and
reasoning. The Open Auction button and chat click both run only `/viewauction <id>`. The explanation
panel can log a purchase into the journal; the journal marks it sold at a price you enter and
compares realized profit with the original estimate.

See [docs/mod.md](docs/mod.md) and [docs/journal.md](docs/journal.md).

## Contracts

`/shared/schemas` holds JSON Schema (draft 2020-12) definitions for the opportunity feed, filters,
valuation explanations, item history, and the WebSocket envelope. Backend tests validate fixtures
against these schemas so the mod and API cannot drift silently.

## Documentation

- [Architecture](docs/architecture.md)
- [Normalizer](docs/normalizer.md)
- [Valuation](docs/valuation.md)
- [API and feed](docs/api.md)
- [Mod](docs/mod.md)
- [Journal](docs/journal.md)
- [Operations](docs/operations.md)
- [Rules compliance](docs/rules-compliance.md)
- [Changelog](CHANGELOG.md)

## License

MIT. See [LICENSE](LICENSE).
