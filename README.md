<h1 align="center">Flipperino</h1>

<p align="center">
  <img src="docs/flipperino.png" alt="Flipperino logo" width="160">
</p>

<div align="center">

[![Modrinth](https://img.shields.io/badge/Modrinth-Flipperino-208a19?style=for-the-badge&logo=modrinth&logoColor=white)](https://modrinth.com/project/VSl8k6gZ)
[![Downloads](https://img.shields.io/github/downloads/yHugoSoares/flipperino/total?style=for-the-badge&label=Downloads&color=208a19&logo=github)](https://github.com/yHugoSoares/flipperino/releases)
[![Version](https://img.shields.io/badge/Version-1.2.0-FFC857?style=for-the-badge)](https://github.com/yHugoSoares/flipperino/releases)
[![License](https://img.shields.io/badge/License-MIT-blue?style=for-the-badge)](LICENSE)
[![Minecraft](https://img.shields.io/badge/Minecraft-26.2-3FD07A?style=for-the-badge)](https://www.minecraft.net/)
[![Fabric](https://img.shields.io/badge/Fabric-0.20.1%2B-blue?style=for-the-badge)](https://fabricmc.net/)
[![Java](https://img.shields.io/badge/Java-25-orange?style=for-the-badge&logo=openjdk&logoColor=white)](https://adoptium.net/)

</div>

**Standalone client-side Hypixel SkyBlock flip detection.** A single Fabric mod jar scans the public
auction API directly, parses item NBT locally, values the active BIN market, alerts on new flips in
chat, and keeps a trade journal. **No Docker, FastAPI, PostgreSQL, or API key is required
to use the mod.**

The player performs every in-game action manually. Deals are delivered as chat alerts; there is no
flip board.

## Design boundary: no gameplay automation

Flipperino is an information tool, not a bot. This is a hard product boundary, not a setting.

- It **never** buys, bids, claims, lists, or re-lists anything for the player.
- It **never** simulates keyboard, mouse, or controller input.
- It **never** sends purchase or inventory packets, and never drives GUI clicks or container
  transactions.
- Chat `[View]` links and `/flipperino open <id>` run exactly one ordinary client command,
  `/viewauction <id>`, so the player opens the auction themselves. The player decides and performs
  any purchase.
- The mod only displays data: chat lines, HUD elements, and screens. It reads public auction data
  directly from `api.hypixel.net`, not through the game connection.

See [docs/rules-compliance.md](docs/rules-compliance.md) for the full allowed/forbidden matrix and
the audit checklist.

## Commands

All features are client-side slash commands. They do not require server permissions.

| Command | Action |
| --- | --- |
| `/flipperino` | Show the command list in chat |
| `/flipperino list` | Print the current deals in chat |
| `/flipperino settings` | Open filters and scanner settings |
| `/flipperino journal` | Open the trade journal |
| `/flipperino status` | Show scanner/feed status and last scan |
| `/flipperino scan` | Force a full market scan now |
| `/flipperino filters` | Show the advanced filter file |
| `/flipperino reload` | Reload config and filters from disk |
| `/flipperino why <auctionId>` | Show the full valuation breakdown |
| `/flipperino open <auctionId>` | Open an auction only if it is still active |
| `/flipperino watch <auctionId>` | Add an auction to the watchlist |
| `/flipperino unwatch <auctionId>` | Remove an auction from the watchlist |
| `/flipperino dnd` | Toggle do-not-disturb |
| `/flipperino help` | Show the command list in chat |

`/flipperino` is a client command: it works in a world without requiring OP or a server plugin.
Commands are also documented in [docs/commands.md](docs/commands.md).

## How it works

```
Public Hypixel auction API
          |
   Concurrent page fetch (Java)
          |
  Base64 -> gzip -> NBT parser
          |
  Canonical feature hash per item
          |
  Cheapest identical BIN vs next-cheapest
          |
  Fees, confidence, risk flags
          |
  Chat alerts / explanation / journal
```

- **Full scan:** default every 60 seconds, aligned with the API cache.
- **Fast poll:** page 0 every 5 seconds, catching newly listed BINs.
- **NBT cache:** each auction's item bytes are decoded once; later scans only parse new ids.
- **Valuation:** for each exact variant, resale is the cheapest of the next active BIN, the local
  sold median, and the sold median of the same item family when that family is tightly priced.
  A 1% undercut is applied because relisting at the competitor's exact price rarely sells, then
  listing and collection fees.
- **Single-listing flips:** a variant with no identical competitor is considered when its item
  family has at least 10 active listings and tight price dispersion (IQR/median <= 0.35). Wide
  families such as Hyperion are excluded, because a clean copy is not comparable to a maxed one.
- **Guardrails:** gaps above 4x the buy price are rejected as broken listings or variants the
  feature hash missed.
- **Sold history:** ended BIN sales are recorded locally in `config/flipperino-sales.json` and
  support the price anchor. They are no longer a hard gate; structural depth can qualify a flip.
- **Confidence:** `high` needs 3+ exact-variant sales, 5+ active listings, 5% margin, and a sale
  within 48h. `med` needs 3+ active listings, or 2+ active with 10+ family listings, or a single
  listing with 15+ family listings and 2+ family sales. Otherwise `low`.

The public auction endpoint is already cached by Hypixel, so ~60 seconds is the practical freshness
floor. An API key raises request quota; it does not bypass that cache, and it is never shipped in the
mod.

## Install

Requirements:

- Minecraft **26.2**
- Fabric Loader **0.20.1**
- Fabric API **0.161.0+26.2**
- Java **25**

Download the latest jar from [Modrinth](https://modrinth.com/project/VSl8k6gZ) or
[Releases](https://github.com/yHugoSoares/flipperino/releases), or build it locally:

```bash
cd mod
./gradlew build
```

Copy `flipperino-<version>.jar` into your instance's `mods/` folder. Launch the game and run
`/flipperino`.

Releases are produced by GitHub Actions on every `v*` tag: the workflow runs the tests, builds the
remapped jar, writes `checksums.txt`, publishes to the GitHub release, and uploads to Modrinth when
`MODRINTH_TOKEN` is set. A tag can also be published manually from the Actions tab
(`Release` → Run workflow).

The mod writes its settings, watchlist, journal, and sold-sale baseline under the instance's
`config/` directory:

- `flipperino.json`
- `flipperino-watchlist.json`
- `flipperino-journal.json`
- `flipperino-sales.json`
- `flipperino-filters.json`

The watchlist is stored in `flipperino-watchlist.json`; there is no separate watchlist screen.

## Configuration

General settings live in `config/flipperino.json`. Filtering, chat formatting, and visibility rules
live in `config/flipperino-filters.json`. Use `/flipperino settings` or edit either file by hand,
then run `/flipperino reload`.

### General settings

| Setting | Meaning |
| --- | --- |
| `minConfidence` | `low`, `med`, or `high`; keep `med` for reliability |
| `purse` | Extra buy-price cap; the lower of `purse` and filter `maxCost` applies |
| `categories` | `PET`, `DUNGEON_WEAPON`, `DRILL`, `MINING_ARMOR`, `FORAGING_TOOL`, `FORAGING_ARMOR`, `FISHING`, `ACCESSORY`; empty means all |
| `alertsEnabled` / `chatAlerts` / `alertSound` / `doNotDisturb` | Alert behavior; chat and sound also require the filter `mod.chat` / `mod.soundOnFlip` |
| `autoJournal` | Mirror purchase/sale chat into the journal (default `true`) |
| `alertCooldownSeconds` / `maxAlertsPerMinute` | Alert rate limits |
| `scanIntervalSeconds` / `fastPollSeconds` | Full scan and page-0 poll cadence |
| `chatDetail` | `detailed`, `normal`, or `simplified` chat layout |
| `showHud` / `hudX` / `hudY` / `hudScale` | Connection indicator and toast placement |
| `colorblind` / `toastEnabled` / `toastSeconds` | Display options |

### Advanced filters

The filter file is the source of truth for the buy-side rules. It is seeded from the general
settings on first launch and supports the shared flip-filter template:

| Field | Meaning |
| --- | --- |
| `whitelist` / `blacklist` | Item ids to allow or reject |
| `minProfit` / `minProfitPercent` | Minimum net profit and margin |
| `minVolume` | Minimum exact-variant sold sales in the 168h window |
| `maxCost` | Maximum buy price |
| `lbin` | Use the next-cheapest identical BIN as a resale anchor |
| `blockHighCompetition` | Reject listings with more than 10 identical active listings |
| `mod.*` | Chat, sound, short numbers, countdown, custom format, and 10-second filter |
| `visibility.*` | Which fields and actions appear in chat alerts |

See [docs/filters.md](docs/filters.md) for the full template and every field.

## Trade journal

Auto journal mirrors `You purchased …` and `You sold …` chat lines by default. You can also open a
deal with `/flipperino why <auctionId>` and click **Log buy**; sales are marked with an entered
gross price from `/flipperino journal`. The journal applies the dated fee schedule and reports
realized profit, ROI, win rate, hold time, and estimate error. See
[docs/journal.md](docs/journal.md).

## Optional backend (development / advanced)

The repository also contains the earlier FastAPI + PostgreSQL pipeline for historical comparables,
replay evaluation, and multi-client feeds. It is **optional** and not needed by the mod. When used,
the Hypixel API key stays in the backend `.env`; it is never sent to clients.

```bash
cp .env.example .env
docker compose up -d --build
```

See [docs/operations.md](docs/operations.md).

## Layout

```
/mod        Fabric client mod (Minecraft 26.2, Java 25) — standalone
/backend    Optional FastAPI collector/valuation API
/shared     JSON Schemas for the optional REST/WebSocket contracts
/docs       architecture, commands, filters, valuation, journal, operations, publishing, compliance
docker-compose.yml
```

## Documentation

- [Commands](docs/commands.md)
- [Advanced filters](docs/filters.md)
- [Architecture](docs/architecture.md)
- [Mod guide](docs/mod.md)
- [Valuation](docs/valuation.md)
- [Journal](docs/journal.md)
- [Operations](docs/operations.md)
- [Publishing](docs/publishing.md)
- [Screenshots (Modrinth)](docs/modrinth/README.md)
- [Rules compliance](docs/rules-compliance.md)
- [Changelog](CHANGELOG.md)

## License

MIT. See [LICENSE](LICENSE).
