# Rules compliance

## Hard boundary

Flipperino is a read-only information tool. The player performs every game action. If a feature
would require the mod to act on the player's behalf, it does not ship.

## Allowed vs forbidden

| Capability | Status | Notes |
| --- | --- | --- |
| Read public auction data | Allowed | Through the official Hypixel API, cached and rate-limited server-side |
| Compute valuations and rankings | Allowed | Pure computation |
| Chat/HUD/screen notifications | Allowed | Display only |
| Highlight an item the player is already viewing | Allowed | Visual overlay only |
| Click an alert to run `/viewauction <id>` | Allowed | One ordinary client command; the player still decides and buys |
| Auto-buy / auto-bid | Forbidden | Never implemented |
| Auto-click or simulated keyboard/mouse input | Forbidden | No input synthesis or input injection |
| Packet-level purchase or GUI transaction | Forbidden | No container-click or interact packets |
| Auto-claim sold auctions or auto-relist | Forbidden | No GUI automation |
| Scripted GUI navigation or container sorting | Forbidden | No server interaction beyond the user's own command |
| Reading game memory or sniffing game traffic | Forbidden | Use the public API only |
| Sending the Hypixel API key to clients | Forbidden | Key stays in backend environment variables |

## Why click-to-`/viewauction` is compliant

The click handler does one thing: it submits the same chat command the player could type manually.
That command opens the auction's view screen. It does not select a slot, confirm a purchase, send a
transaction packet, or bypass any confirmation. The purchase remains a deliberate player action
inside the vanilla GUI.

Implementation rules for this feature (Milestone 6):

- The handler must call the client's standard chat-command path, not construct packets.
- It must not chain commands, retry, or run on a timer.
- It must be a direct response to a user click, never an automatic reaction to a new opportunity.

Implemented as `ClickEvent.RunCommand("/flipperino open <id>")` on the chat line and
`Screen.clickCommandAction` from the explanation panel. The command validates that the id is safe
and still active before sending the same `/viewauction <id>` the player could type manually. No
packet or container interaction code exists in the mod. The trade journal is manual: purchases are
logged from a button, and sales require an entered price. No chat scraping or purchase detection is
used.

## Network policy

- The shipping mod is standalone and reads public auction data directly from `api.hypixel.net`.
  It sends no player identity, UUID, session token, chat, inventory, or game-connection data.
- The optional backend also uses the same public, documented endpoints and honors cache headers,
  `429` responses, and `Retry-After`.
- The mod never sends the Hypixel API key. If a key is configured for the optional backend, it lives
  in `.env` / deployment secrets and is never baked into an image, logged, or sent to clients.
- The repository contains only `.env.example` with placeholder values.
- The only writable locations are the Fabric config directory (`config/flipperino*.json`) and
  standard temporary files created by the build/test tooling. The mod never writes to game files,
  launcher profiles, or the user's home directory.

## Audit checklist

Reviewers should be able to confirm each item by reading code:

1. No calls to input simulation APIs (`KeyBinding.setKeyPressed`, `InputUtil`, robot classes).
2. No outbound packet construction for interactions, containers, or chat beyond the user-initiated
   command path.
3. No scheduled tasks that act without a user gesture.
4. No reflection into GUI internals to trigger slot actions.
5. The mod network layer talks only to `api.hypixel.net` (hardcoded) and contains no API keys,
   session tokens, or dynamic code loading. Remote auction ids are validated before they are used
   in any command string.
6. Every user-visible action that changes game state is absent from the codebase.

A useful grep baseline:

```bash
rg -n "setKeyPressed|InputUtil|Robot|sendPacket|interactBlock|clickSlot|Container" mod/src
rg -n "ProcessBuilder|Runtime\\.getRuntime|Class\\.forName|URLClassLoader|getSession|accessToken|Clipboard|getenv" mod/src
```

Hits must be justified in review; a display-only mod should have none in gameplay paths.

## Reporting

If any change would cross the boundary, stop and raise it before merging. The compliance section in
the README and this document must be updated together with any behavior change.
