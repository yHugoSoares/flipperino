# Commands

All Flipperino commands are **client-side**. They do not require OP, a server plugin, or any
permission. Run them from the chat box while connected to a world.

| Command | Action |
| --- | --- |
| `/flipperino` | Show the command list in chat |
| `/flipperino list` | Print the current deals in chat |
| `/flipperino settings` | Open filters, alert settings, and scan cadence |
| `/flipperino journal` | Open the trade journal |
| `/flipperino status` | Show feed status, opportunity count, active BIN count, last scan, last error |
| `/flipperino scan` | Force a full market scan immediately |
| `/flipperino filters` | Print the advanced filter file path and thresholds |
| `/flipperino reload` | Reload `flipperino.json` and `flipperino-filters.json` from disk |
| `/flipperino open <auctionId>` | Run `/viewauction` only if the local market still sees it |
| `/flipperino why <auctionId>` | Open the valuation breakdown for a deal |
| `/flipperino watch <auctionId>` | Add an auction to the watchlist |
| `/flipperino unwatch <auctionId>` | Remove an auction from the watchlist |
| `/flipperino dnd` | Toggle do-not-disturb |
| `/flipperino help` | Print the command list in chat |

## Examples

```text
/flipperino
/flipperino settings
/flipperino scan
/flipperino filters
/flipperino reload
/flipperino status
/flipperino watch 0086c129633945a2ac497432dec6643b
/flipperino unwatch 0086c129633945a2ac497432dec6643b
```

## Notes

- The settings screen and journal each have a **Close** button.
- Deals are delivered as chat alerts automatically; `/flipperino list` prints the current snapshot
  without opening a window.
- `scan` starts a full page fetch in the background. The fast poll continues on its own cadence.
- `status` is useful when you expect opportunities but none are appearing; it reports the last
  scan time and any fetch error.
- Alerts are clickable chat messages. Clicking one runs `/viewauction <auctionId>`; it never buys,
  bids, or claims anything.
- No keybind is required or registered. If another mod binds the same keys, use the commands.
