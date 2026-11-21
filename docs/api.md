# API and feed

This document describes the **optional backend API** in `/backend`. The shipping mod is standalone
and does not use these endpoints. The backend is useful for historical comparables, replay, and
multi-client feeds.

Base URL for local Docker Compose: `http://127.0.0.1:8000` (or `FLIPPERINO_API_PORT`). There is no
authentication in the MVP; run it locally or behind your own reverse proxy. The mod never sends
game actions to this API.

## Filters

REST and WebSocket endpoints share the same query parameters:

| Parameter | Type | Meaning |
| --- | --- | --- |
| `min_profit` | integer coins | Minimum `netProfit` |
| `min_margin` | 0–1 | Minimum net margin |
| `min_confidence` | `low`, `med`, `high` | Minimum confidence; default `med` |
| `max_price` | integer coins | Maximum buy price |
| `purse` | integer coins | Hard purse cap; combined with `max_price` by taking the lower |
| `categories` | comma list | `PET`, `DUNGEON_WEAPON`, `DRILL`, `MINING_ARMOR`, `FORAGING_TOOL`, `FORAGING_ARMOR`, `FISHING`, `ACCESSORY` |
| `blacklist` | comma list | Item ids to exclude |
| `whitelist` | comma list | If present, only these item ids |
| `limit` | 1–500 | Maximum results |

Invalid values return `422` over REST or an `error` frame over WebSocket.

## `GET /opportunities`

```bash
curl "http://127.0.0.1:8000/opportunities?min_confidence=med&purse=50000000&limit=20"
```

Returns a JSON array; each element conforms to `shared/schemas/opportunity.json`.

```json
{
  "id": "opp_<auction-id>",
  "auctionId": "<auction-id>",
  "item": {
    "itemId": "HYPERION",
    "name": "Heroic Hyperion",
    "tier": "MYTHIC",
    "category": "DUNGEON_WEAPON",
    "featureHash": "9f2c4a7d1e5b8c30"
  },
  "buyPrice": 4200000,
  "resale": { "low": 5100000, "median": 5600000, "high": 6100000 },
  "netProfit": 1305000,
  "margin": 0.311,
  "confidence": "high",
  "expectedHoldHours": 18.5,
  "riskFlags": [],
  "endsAt": "2026-11-21T18:45:00+00:00",
  "updatedAt": "2026-11-21T12:00:00+00:00"
}
```

Opportunities are generated from cached valuations. A listing with no comparables is not returned.

## `GET /items/{item_id}/history`

```bash
curl "http://127.0.0.1:8000/items/HYPERION/history?feature_hash=<hash>&days=30&limit=500"
```

Requires the canonical `feature_hash` (not just the item id). Returns `item-history.json`: sold BIN
points with `soldAt`, `salePrice`, optional `buyPrice`, and `featureHash`.

## `GET /valuations/{auction_id}`

Returns `valuation-explanation.json`: buy price, fee breakdown, resale range, comparable count,
confidence, warnings (risk flags), reasoning, model version, and computation time. Returns `404`
when no valuation with an estimate exists.

## `WS /ws/opportunities`

Same filters in the query string, for example:

```
ws://127.0.0.1:8000/ws/opportunities?min_profit=1000000&min_confidence=med&purse=50000000
```

On connect the server sends a `snapshot`:

```json
{
  "type": "snapshot",
  "ts": "2026-11-21T12:00:00+00:00",
  "sequence": 12,
  "payload": { "opportunities": [ ... ], "count": 1 }
}
```

Then it sends `opportunity` frames using the same opportunity payload:

```json
{
  "type": "opportunity",
  "ts": "2026-11-21T12:01:00+00:00",
  "sequence": 13,
  "payload": { "id": "opp_...", "auctionId": "...", "...": "..." }
}
```

Heartbeats arrive every 20 seconds (or immediately after a client sends `ping`):

```json
{ "type": "heartbeat", "ts": "...", "sequence": 13, "payload": { "serverTime": "..." } }
```

Errors close the socket with a code:

```json
{ "type": "error", "ts": "...", "sequence": 0,
  "payload": { "code": "INVALID_FILTERS", "message": "..." } }
```

All frames validate against `shared/schemas/ws-envelope.json`.

### Client behavior (Milestone 6)

- Reconnect with exponential backoff and jitter; re-send the same filters.
- Treat the snapshot as authoritative, then apply opportunity frames keyed by `auctionId`.
- Ignore unknown fields and frames; validate before rendering.
- `sequence` is informational. Do not assume frames are gap-free across reconnects.
- Slow clients have the oldest queued frame dropped (queue cap 200); the snapshot on reconnect
  repairs state.

## Operational notes

- The hub is in-process: run a single API worker for the MVP.
- Ranking values up to 2000 new/stale candidates per cycle and caches results for 10 minutes.
- Alerts are persisted in `alerts`; the top 500 ranked opportunities are synced, and the top 200 are
  published over the WebSocket.
- No API authentication. Do not expose the service publicly without adding auth and TLS.
