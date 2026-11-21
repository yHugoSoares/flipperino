# Operations

## Standalone mod vs optional backend

The shipping mod is standalone. It scans the public Hypixel API directly and needs **no Docker,
PostgreSQL, FastAPI, API key, or network service** beyond `api.hypixel.net`.

Everything in this document applies to the **optional development backend** in `/backend`, used for
historical comparables, replay evaluation, and multi-client feeds. Mod users can ignore it.

## Deployment shape

The optional backend is a single FastAPI process plus PostgreSQL. Docker Compose is the supported
local shape:

```bash
cp .env.example .env       # set POSTGRES_PASSWORD
docker compose up -d --build
curl http://127.0.0.1:8000/readyz
```

**Run one API worker for the MVP.** `/ws/opportunities` fans out from an in-process hub; multiple
workers would each have their own subscribers and sequence. Scaling out requires a shared bus
(PostgreSQL LISTEN/NOTIFY or similar) and a stable load-balancer strategy for WebSockets.

## Configuration

All backend settings use the `FLIPPERINO_` prefix and can be placed in `.env`:

| Variable | Default | Purpose |
| --- | --- | --- |
| `FLIPPERINO_ENV` | `dev` | Environment label in logs |
| `FLIPPERINO_LOG_LEVEL` | `INFO` | Python log level |
| `FLIPPERINO_DATABASE_URL` | — | `postgresql+asyncpg://...` (required for data) |
| `FLIPPERINO_COLLECTOR_ENABLED` | `false` | Starts collector + normalizer + ranking + cleanup |
| `FLIPPERINO_COLLECTOR_INTERVAL_SECONDS` | `55` | Start-to-start cycle; must stay under the 60s ended-feed window |
| `FLIPPERINO_COLLECTOR_PAGE_DELAY_SECONDS` | `0.2` | Pacing between auction pages |
| `FLIPPERINO_COLLECTOR_MAX_PAGES` | `0` | Debug cap; partial snapshots are refused by persistence |
| `FLIPPERINO_NORMALIZER_BATCH_SIZE` | `1000` | Auctions per normalization batch |
| `FLIPPERINO_NORMALIZER_INTERVAL_SECONDS` | `10` | Idle wait when no pending auctions |
| `FLIPPERINO_VALUATION_TTL_MINUTES` | `10` | Revalue candidates after this window |
| `FLIPPERINO_RANKING_INTERVAL_SECONDS` | `60` | Ranking/valuation cycle |
| `FLIPPERINO_RANKING_VALUATION_LIMIT` | `2000` | Candidates valued per cycle |
| `FLIPPERINO_RANKING_PUBLISH_LIMIT` | `200` | Opportunities published per cycle |
| `FLIPPERINO_RETENTION_DAYS` | `30` | Cleanup window for old sales/auctions/runs |
| `FLIPPERINO_CLEANUP_INTERVAL_HOURS` | `24` | Cleanup cadence |
| `HYPIXEL_API_KEY` | — | Optional; server-side only |
| `FLIPPERINO_API_PORT` | `8000` | Host port published by Compose |
| `FLIPPERINO_ALLOWED_HOSTS` | `localhost,127.0.0.1,[::1],testserver` | Host header allowlist (DNS-rebinding protection) |
| `FLIPPERINO_ALLOWED_ORIGINS` | — | Extra WebSocket origins; empty allows only non-browser clients and localhost pages |
| `FLIPPERINO_MAX_WS_CONNECTIONS` | `64` | Concurrent WebSocket limit per API worker |

The collector is opt-in so CI and local UI work never call Hypixel by accident.

## Migrations

Compose runs `alembic upgrade head` before uvicorn starts. Manual commands:

```bash
docker compose exec api alembic current
docker compose exec api alembic check
docker compose exec api alembic upgrade head
```

`alembic check` must report no new upgrade operations after model changes.

## Data lifecycle and retention

| Data | Retention |
| --- | --- |
| `auctions` + `item_features` + `valuations` + `alerts` | 30 days after the last observation for sold/expired rows |
| `sales` | 30 days after sale time |
| `snapshot_runs` | 30 days |
| Active listings | Never deleted by cleanup |

Cleanup runs immediately on pipeline startup and then daily. It deletes sales first, then child rows
for expired inactive auctions, then the auctions, then old snapshot runs. It never deletes an
active listing. Comparables use a 7-day window, so the 30-day default preserves every input the
valuation engine can use.

Manual run:

```bash
docker compose exec api python -m flipperino.maintenance --days 30
```

Raw auction JSON is stored inside `auctions`; deleting an old auction removes its raw payload.

## Health and readiness

- `GET /healthz` — process liveness, does not touch the database.
- `GET /readyz` — executes `SELECT 1`; returns `503` when the database is unavailable.
- Compose and CI use `/readyz`.
- WebSocket clients reconnect with backoff when the feed drops.

## Logging

- Uvicorn access logs plus an application request log: method, path, status, duration.
- Health/readiness requests log at `DEBUG` to avoid noise.
- WebSocket connect/disconnect logs include the client address and parsed filters.
- Collector cycles, normalization batches, ranking refreshes, and cleanup summaries log counts.
- Expected upstream failures (429, malformed frames, HTTP errors) are warnings; unexpected
  exceptions include stack traces.
- No API keys, auction raw payloads, or player identifiers are logged.

## Security

- There is **no authentication** on the MVP API. Bind to localhost or put it behind an authenticated
  reverse proxy with TLS before exposing it.
- Compose publishes the API on `127.0.0.1` only. Host-header validation rejects requests whose
  `Host` is not in `FLIPPERINO_ALLOWED_HOSTS`, which blocks DNS-rebinding attempts against the
  local service. If you deliberately expose the API behind a reverse proxy, add that proxy's public
  hostname to the allowlist (never use `*` on an untrusted network).
- Browser WebSockets are origin-checked. Only non-browser clients (such as the mod, which sends no
  `Origin`) and localhost pages are accepted by default. Add trusted remote UI origins to
  `FLIPPERINO_ALLOWED_ORIGINS` explicitly; `*` disables the check and should only be used behind
  another access control layer.
- Concurrent WebSocket connections are capped by `FLIPPERINO_MAX_WS_CONNECTIONS`.
- Responses set `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`,
  `Referrer-Policy: no-referrer`, and `Cache-Control: no-store`.
- Query filters are length-bounded so a single request cannot force unbounded ranking work.
- Auction NBT is decoded with encoded, decoded, and decompressed-size limits; a malformed or
  compressed payload cannot expand into unbounded memory.
- The Hypixel API key, if used, stays in the backend environment. It must never be shipped in the
  mod or committed. The collector refuses to send the key to a non-HTTPS base URL.
- The shipping mod is standalone and reads public auction data directly from `api.hypixel.net`;
  the optional backend is used only for historical comparables and multi-client feeds. Neither
  path sends the player's identity, session token, or game connection data.
- PostgreSQL is not published to the host by Compose.

## Backups

Back up the `pgdata` volume or use `pg_dump`:

```bash
docker compose exec -T db pg_dump -U flipperino flipperino > flipperino.sql
```

Restore into a fresh volume before starting the API.

## Troubleshooting

| Symptom | Check |
| --- | --- |
| `/readyz` 503 | `docker compose ps`, database health, `FLIPPERINO_DATABASE_URL` |
| No opportunities | Ranking may still be building valuations; inspect `valuations` count and API logs |
| All opportunities low confidence | Live history is thin; low is opt-in and single-comparable listings are excluded; check `sales` volume and replay coverage |
| A deal looks above market | The ranking requires the target to be the cheapest identical active BIN and caps resale at the next-cheapest; refresh the feed |
| WS disconnected/reconnecting | Backend down, port mismatch in `flipperino.json`, or single-worker assumption violated |
| Migration failure | `docker compose logs api`, run `alembic current`/`check` |
| Huge database | Lower `FLIPPERINO_RETENTION_DAYS`, run maintenance manually, inspect `pg_total_relation_size` |
| Fees look wrong | Verify the dated schedule in `docs/valuation.md` and `journal/TradeFees.java`; it is docs-only verified |

## Release checklist

1. `cd backend && ruff check . && mypy . && pytest`
2. `cd mod && ./gradlew build`
3. `docker compose up -d --build` and `curl /readyz`
4. `docker compose exec api alembic check`
5. Confirm no `.env` or credentials are tracked: `git status --ignored`
6. Update `CHANGELOG.md`, `README.md`, and any changed docs.
7. Tag the release; keep the mod jar version and backend version aligned.
