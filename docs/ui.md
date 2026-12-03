# UI

Flipperino is display-only. Every action is a button or a chat component the player clicks; there
is no auto-buy, auto-click, auto-claim, auto-relist, simulated input, or container interaction.

All strings are in `assets/flipperino/lang/en_us.json`. Previews are rendered by
`python3 docs/ui/render.py` from the same palette and layout constants as the mod.

Deals are chat-only. The flip board and watchlist screens were removed; the menu now has three
tabs: Journal, Settings, and Status. The Modrinth gallery is rendered into `docs/modrinth/`.

## HUD: status + toasts

![HUD toasts](ui/hud.png)

```
                                                        ■ connected · 12s
                                    ┌──────────────────────────────┐
                                    │ [Lvl 151] Rose Dragon    MED │
                                    │ buy 402.5M  → 466.0M         │
                                    │ +54.5M 13%              12s  │
                                    ├──────────────────────────────┤
                                    │ Accretion Talisman      HIGH │
                                    │ buy 8.20M  → 9.60M           │
                                    │ +1.15M 14%               2m  │
                                    └──────────────────────────────┘
```

- Top-right, newest first, **max 3** stacked.
- Each toast: item, buy, resale estimate, net profit, confidence, data age.
- **Click a toast to dismiss it**; it also expires after `toastSeconds` (default 12 s).
- Position, scale (75–150%), and colorblind palette live in **Settings → Display**.
- Frame cost is recorded every frame and shown in **Status → HUD frame cost**.

## Chat alert

![Chat alert](ui/chat.png)

```
» Heroic Hyperion  10.0M → 12.0M  +1.64M 16%  HIGH  [View]
```

- Three styles, switched in **Settings → Alerts → Chat style**:
  - **Detailed:** three lines with confidence, countdown, warnings, `[View] [Why] [Watch]`.
  - **Normal (default):** two lines: name/profit/`[View]`, then buy → sell and confidence.
  - **Simplified:** one line: item, profit, `[View]`.
- Hovering any line or `[View]` shows the full breakdown: exact buy, resale low/median/high, net
  profit range, fee split, confidence, data age, time left, plain-language warnings, and
  “Estimate only. Not guaranteed.”
- `[View]` runs `/flipperino open <id>`, which checks the local active set before `/viewauction`.
- Duplicate auctions are suppressed; `AlertPolicy` enforces cooldown and the per-minute cap.
- Alerts are suppressed while the scanner is not connected and when data is older than 180 s.

## Chat-only deal feed

New deals are delivered as chat alerts; there is no flip board or watchlist window. `/flipperino
list` prints the current snapshot in chat, and `/flipperino why <auctionId>` opens the full
reasoning screen.

### Colorblind palette

Confidence is always color **and** a label (`HIGH`, `MED`, `LOW`). The colorblind palette maps
high → cyan, med → gold, low → magenta; profit keeps its `+`/`-` sign.

### Detail panel

![Valuation detail](ui/explanation.png)

Purchase price, resale low/median/high, net profit range after fees, fee split, comparable sales
summary, data age, time left, and risk flags in plain language. Actions: **View**, **Watch**,
**Log buy**, **Reload**, and **Open**.

## Settings

![Settings — General](ui/settings-general.png)

![Settings — Alerts](ui/settings-alerts.png)

![Settings — Display](ui/settings-display.png)

- **General:** full scan interval, max price, min profit, purse, backend URL, and automatic
  journal tracking. The max price and min profit boxes write to the advanced filter file.
- **Filters:** min confidence, min profit %, min volume, max extra info fields, eight category
  toggles. The remaining filter and visibility options live in `config/flipperino-filters.json`.
- **Alerts:** cooldown, alerts/minute, toast seconds, chat style (Detailed/Normal/Simplified),
  Toast/Chat/Sound/DND channels, master switch.
- **Display:** HUD on/off, colorblind palette, HUD scale, drag-to-move preview.

Settings persist in `config/flipperino.json`; `serverUrl` is now persisted too.

## Journal

![Journal](ui/journal.png)

```
Open 3 · invested 21.0M · estimated +4.90M
Sold 12 · realized +18.6M · ROI 22% · win 75% · hold 31.2h · MAE 480.0K
[ACCESSORY +7.10M] [MINING_ARMOR +4.80M] [PET +3.20M] [DRILL +2.10M]
ITEM                    STATE  BUY    EST      SOLD    REALIZED  ERROR  HOLD
Jaded Helmet of Divan   SOLD   18.9M  +2.40M   21.4M   +1.86M    +540K  30.0h
[Lvl 151] Rose Dragon   OPEN   402.5M +54.5M   -       -         -      -
```

- **Automatic tracking:** purchases and sales are mirrored from Hypixel chat
  (`You purchased …`, `You sold …`, `Your auction of … sold …`). Toggle it with
  **Settings → General → Auto journal**. It reads chat only; it never buys, sells, or clicks.
- Manual logging still works from the detail panel, and clicking an entry lets you edit a sale.
- Estimated vs realized profit, estimate error, hold time, per-category summary.
- **Export CSV** writes `config/flipperino-journal.csv`.

## Status

![Status](ui/status.png)

Connection state, last update, active BINs, local sales, opportunities, watchlist, journal size,
scan cadence, backend URL, last error, and HUD frame cost (average / p99). Buttons: Rescan,
Settings, Help.

## Empty and stale states

- **Empty:** `/flipperino list` prints “no current deals” plus a hint that alerts arrive
  automatically.
- **Stale / disconnected:** banner in Status; alerts are paused.
- **Loading:** comparables show “Loading comparables…”.
- **Error:** the last scanner error appears in Status; comparables show the error inline.

## Palette

| Token | Hex | Use |
| --- | --- | --- |
| Panel | `#0E131A` | Screen body |
| Panel alt | `#151C26` | Sidebar, chips, cards |
| Border | `#243040` | Panels, buttons, rows |
| Text | `#E8EEF6` | Primary values |
| Muted | `#8A99AD` | Secondary values |
| Faint | `#5A6879` | Labels and hints |
| Gold | `#FFC857` | Brand, watchlist, attention |
| Green | `#3FD07A` | Profit, enabled, high confidence |
| Orange | `#FFA23A` | Warnings, medium confidence |
| Red | `#FF5C6C` | Loss, errors, close, low confidence |
| Blue | `#58A6FF` | Resale, navigation, sort, log buy |
| Cyan / Gold / Magenta | `#4DD8FF` / `#FFC857` / `#FF6FB5` | Colorblind high / med / low |

## Modrinth gallery

`docs/modrinth/` contains 1280×720 gallery images in upload order: cover, chat alerts, HUD toasts,
valuation detail, journal, settings, and status. Regenerate both the docs previews and the gallery
with:

```bash
python3 docs/ui/render.py
```
