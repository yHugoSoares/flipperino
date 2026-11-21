# UI previews

Rendered from the same palette and layout constants as the mod
(`ui/Theme.java`, `ui/FlipListScreen.java`, `ui/ExplanationScreen.java`,
`ui/ConfigScreen.java`, `ui/ChatCards.java`). Regenerate with:

```bash
python3 docs/ui/render.py
```

## Menu shell

![Flip board](ui/flip-list.png)

A SkyHanni-style left rail holds navigation, so the board is a menu rather than
a single screen:

- **Flips** — the full deal board.
- **Watched** — the same board filtered to the watchlist.
- **Journal** — logged buys and realized profit.
- **Settings** — sectioned configuration.
- **Help** — commands and behavior notes.

The board itself:

- Dark panel with a gold rule under the title and a live feed pill.
- A single confidence bar on the left of every row: green `high`, orange `med`,
  red `low`.
- Zebra rows, hover outline, right-aligned `BUY / PROFIT / MARGIN`,
  `ENDS` countdown, a green **OPEN** button on every row, and a star toggle for
  the watchlist. Clicking elsewhere on the row opens the full breakdown.
- Color-coded toolbar: blue sort, gold watch filter, green rescan, red close.
- Sidebar footer always shows the watchlist and total deal count.

## Deal detail

![Deal detail](ui/deal-detail.png)

- Three cards at the top: **Buy**, **Resale**, **Profit**.
- Compact key/value rows for resale range, fees, comparables, hold time.
- `WHY THIS FLIP` bullets mirror the valuation explanation exactly.
- `PLAN` states the buy price, relist price, expected hold, and that every
  purchase is manual.
- Warning pills use the same orange as `med` confidence.
- Bottom actions: Back, Watch, Log buy, Reload, Open.

## Settings menu

![Settings — General](ui/settings.png)

![Settings — Filters](ui/settings-filters.png)

![Settings — Alerts](ui/settings-alerts.png)

- Four sections in the left rail: **General**, **Filters**, **Alerts**,
  **Display**. Only the active section's controls exist, so the form never
  becomes a wall of fields.
- Save, Cancel, and Reset stay pinned at the bottom of every section.
- Confidence cycles low → med → high on the blue button.
- **Chat alert style** cycles Simplified → Normal → Detailed; Normal is the default.
- Green means enabled, slate means disabled, red means reset.

## Chat overhaul

![Chat card](ui/chat.png)

Alerts have three styles, switched in **Settings → Alerts → Chat alert style**:

- **Detailed** — three lines with confidence, countdown, risk flags, and
  `[Open] [Why] [Watch]`.
- **Normal** (default) — two lines: profit and `[Open]`, then buy/sell and
  confidence.
- **Simplified** — one line: item, profit, `[Open]`.

The detailed card:

1. `» FLIP` in gold plus the item name.
2. Buy price, an arrow, the resale anchor, then the post-fee profit and margin.
3. Confidence, countdown, risk flags, and clickable `[Open] [Why] [Watch]`.

Every action is a `RunCommand` click event:

| Action | Command |
| --- | --- |
| `[Open]` | `/flipperino open <auctionId>` |
| `[Why]` | `/flipperino why <auctionId>` |
| `[Watch]` | `/flipperino watch <auctionId>` |

`/flipperino help` and `/flipperino status` use the same gold `»` prefix, muted
labels, and colored values, so chat output matches the screens.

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

## Notes

- These are layout mockups, not screenshots. The in-game font is Minecraft's
  pixel font; the mockups use a monospace font for comparable character widths.
- Every screen keeps all actions on visible buttons or clickable chat text. No
  keybind is required, and the mod never auto-buys or automates gameplay.
