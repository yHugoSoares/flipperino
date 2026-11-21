# Mod

Client-only Fabric mod for Minecraft 26.2 (Java 25). It connects to the Flipperino backend, shows a
connection indicator, and emits clickable chat alerts. It never automates gameplay.

## Install

1. Start the backend (see README).
2. Build with `cd mod && ./gradlew build`.
3. Put `mod/build/libs/flipperino-<version>.jar` in the client `mods/` folder.
4. Install Fabric Loader 0.20.1 and Fabric API 0.161.0+26.2 for Minecraft 26.2.
5. Launch once; the mod writes `config/flipperino.json`.

If the backend runs on a non-default port, edit `serverUrl`. For example, the development `.env` in
this repo uses port 8080, so the URL becomes `ws://127.0.0.1:8080/ws/opportunities`.

## Configuration

The file is created on first launch. `0` means "no cap" for `maxPrice` and `purse`; when both are
set, the lower value wins.

```json
{
  "serverUrl": "ws://127.0.0.1:8000/ws/opportunities",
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
  "showHud": true,
  "hudX": 4,
  "hudY": 4
}
```

| Setting | Meaning |
| --- | --- |
| `serverUrl` | WebSocket endpoint; must start with `ws://` or `wss://` |
| `minProfit` | Minimum expected net profit in coins |
| `minMargin` | Minimum net margin (0–1) |
| `minConfidence` | `low`, `med`, or `high`; keep `med` unless you want experimental outliers |
| `maxPrice` / `purse` | Buy-price caps; the lower applies |
| `categories` | `PET`, `DUNGEON_WEAPON`, `DUNGEON_ARMOR`; empty means all |
| `blacklist` / `whitelist` | Item ids; whitelist, when non-empty, is exclusive |
| `alertsEnabled` | Master switch for chat alerts |
| `alertSound` | Play a ping with each alert |
| `doNotDisturb` | Suppress alerts without disconnecting |
| `alertCooldownSeconds` | Minimum spacing between alerts |
| `maxAlertsPerMinute` | Hard alert rate cap |
| `showHud` / `hudX` / `hudY` | Connection indicator and position |

Values are normalized on load (invalid URLs and confidence levels fall back to defaults, lists are
uppercased and deduplicated, numeric ranges are clamped).

The F9 settings screen edits a draft and saves it, then restarts the feed with the new URL and
filters. The file can still be edited manually between sessions.

The mod sends the same filters to the backend as query parameters, so the server does not rank
listings the player cannot afford or does not want.

## Screens and keys

| Key | Screen |
| --- | --- |
| `F8` | Flip list |
| `F9` | Settings |
| `F10` | Trade journal |

Both keys are registered with Fabric's key-mapping API and can be rebound in vanilla Controls.

**Flip list.** A sortable view of the current feed (profit, margin, confidence, ending), with a
watchlist filter, manual REST refresh, a Settings button, and close. Clicking a row opens the
explanation panel. The `[+]` / `[ ]` marker toggles the watchlist for that auction. Rows show item,
buy, profit, margin, confidence, and time remaining; narrower windows drop the buy/margin columns
and keep the essential values.

**Explanation panel.** Fetches `/valuations/{auction_id}` asynchronously and shows buy price, resale
range, listing/collection fees, net profit, comparable count and window, confidence, expected hold,
warnings, and the full reasoning list. Buttons: Back, Watch/Unwatch, Reload, and Open auction.
Open auction calls the standard command path with `/viewauction <id>`; the player still buys manually.

**Watchlist.** Stored in `config/flipperino-watchlist.json` as auction ids. It survives restarts and
is filterable from the flip list.

**Journal.** `F10` opens entries logged from the explanation panel. “Log buy” captures the auction,
item, buy price, estimated resale/net, confidence, flags, and timestamp. The entry screen accepts a
gross sale price, applies the dated fee schedule, and records realized profit and estimate error.
The journal header shows open invested coins, realized profit, ROI, win rate, average hold time, and
mean absolute estimate error. Entries persist in `config/flipperino-journal.json`; sold entries can
be deleted but not re-priced. See [journal.md](journal.md).

## Connection behavior

- Connects on client startup.
- Reconnects with exponential backoff and jitter: 1s, 2s, 4s, … capped at 60s.
- Resets backoff after a successful open.
- Discards malformed frames and oversized messages without crashing the client.
- Handles fragmented WebSocket text frames.
- The HUD shows `connected`, `connecting`, `reconnecting`, `disconnected`, or `offline`.
- Chat receives a status line only when the status changes.

Network callbacks are marshalled onto the Minecraft client thread before touching chat or HUD code.

## Alert rules

1. The backend sends a `snapshot` on connect. Those opportunities are **primed** (marked seen) but
   do not alert, so reconnects do not spam. The flip list displays the current set instead.
2. Subsequent `opportunity` frames are deduped by `id` for 30 minutes.
3. Client-side filters are checked again, so a stale server filter cannot alert an item outside the
   player's caps.
4. `alertsEnabled` and `doNotDisturb` suppress alerts; suppressed items are marked seen and are not
   queued for later.
5. Cooldown (`alertCooldownSeconds`) and rate cap (`maxAlertsPerMinute`) are enforced before an
   alert is emitted.
6. Each alert is a client system chat line. The item text has a click event that runs exactly
   `/viewauction <auction-id>`. The player still opens the auction and purchases manually.

No purchase, bid, claim, relist, packet, or GUI interaction is implemented.

## Threading and structure

```
config/   JSON load/save, validation, watchlist
feed/     WebSocket client, store, URL/filter encoding, envelope parsing, reconnect policy
alert/    pure dedupe/cooldown/filter policy and formatting
rest/     async explanation/history client and parsing
journal/  manual entries, dated fees, realized-profit statistics
ui/       screens, Minecraft chat, sound, and HUD adapters
```

`alert`, `feed`, `rest`, and `journal` do not import Minecraft UI classes, which is why they are
unit-testable without a game client.

## Known limits

- The UI was compile-verified and pure logic is unit-tested; it has not been visually inspected in a
  running game in this environment.
- The flip list is a custom-rendered paginated table, not a scrollable `ObjectSelectionList`; mouse
  wheel paging is supported.
- Watchlist entries are auction ids, so they naturally disappear when the auction leaves the feed.
- Journal sales are entered manually; sold entries cannot be re-priced (delete and re-log instead).
