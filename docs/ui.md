# UI

Flipperino is display-only. Every action is a button or a chat component the player clicks; there
is no auto-buy, auto-click, auto-claim, auto-relist, simulated input, or container interaction.

All strings are in `assets/flipperino/lang/en_us.json`. Previews are rendered by
`python3 docs/ui/render.py` from the same palette and layout constants as the mod.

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

## Main screen

![Flip board](ui/flip-list.png)

```
+--------------------------------------------------------------------------+
| Tabs: Flips | Watchlist | Journal | Settings | Status                    |
+-------------------------------------+------------------------------------+
| ITEM   PRICE  PROFIT MARGIN CONF AGE| Jaded Helmet of Divan              |
| [Lvl 151] Rose Dragon    ...   OPEN | +2.40M  Margin 13%          MED    |
| Fleet Titanium Drill     ...   OPEN | Buy 18,900,000                     |
| Accretion Talisman       ...   OPEN | Resale 19.4M / 21.4M / 23.2M       |
| ...                                 | Net range +540K to +3.66M          |
|                                     | Fees 642K · Data 12s ago           |
|                                     | Comparables 6 sold / 168h          |
|                                     | Risk flags [THIN_COMPETITORS] ...  |
+-------------------------------------+------------------------------------+
| Min profit: 500K | Confidence: MED | Cap: none | Category: All         |
+--------------------------------------------------------------------------+
```

- **Tabs:** Flips, Watchlist, Journal, Settings, Status. The active tab is bright with a gold
  underline; `Escape` closes the screen.
- **Split view** at ≥720×300 logical pixels; below that, a row opens the full reasoning screen.
- **Sortable columns:** click ITEM / PRICE / PROFIT / MARGIN / CONF / AGE. The choice is stored in
  `flipperino.json` and restored on launch.
- **Rows:** confidence bar, item, price, net profit, margin, confidence, data age, and a green
  **OPEN** button. Clicking elsewhere selects the row for the detail panel.
- **Keyboard:** Up/Down move the selection, Enter opens the selected auction, Escape closes.
- **Stale data:** a red/gold banner appears and alerts are paused.

### Colorblind palette

![Flip board, colorblind](ui/flip-list-colorblind.png)

Confidence is always color **and** a label (`HIGH`, `MED`, `LOW`). The colorblind palette maps
high → cyan, med → gold, low → magenta; profit keeps its `+`/`-` sign.

### Detail panel

Purchase price, resale low/median/high, net profit range after fees, fee split, comparable sales
summary, data age, time left, and risk flags in plain language. Actions: **View**, **Watch**,
**Log buy**, **Full** (reasoning).

### Filter bar

Four cycling controls, persisted on change:

| Control | Values |
| --- | --- |
| Min profit | 0, 100K, 500K, 1M, 5M |
| Confidence | low, med, high |
| Cap | none, 10M, 50M, 100M, 500M |
| Category | All, Accessory, Pet, Drill, Mining, Foraging, Foraging armor, Fishing, Dungeon |

## Settings

![Settings — General](ui/settings-general.png)

![Settings — Alerts](ui/settings-alerts.png)

![Settings — Display](ui/settings-display.png)

- **General:** full scan interval, max price, min profit, purse, backend URL, and automatic
  journal tracking.
- **Filters:** min confidence, min margin, eight category toggles.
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

![Empty state](ui/empty.png)

- **Empty:** “NO FLIPS YET” plus a hint to change filters or rescan.
- **Stale / disconnected:** banner in the flip board and Status, alerts paused.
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

## Regenerate

```bash
python3 docs/ui/render.py
```
