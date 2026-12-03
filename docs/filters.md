# Advanced filters

The filter file lives at `config/flipperino-filters.json`. It is created on first launch, seeded
from the general Settings values, and can be edited by hand. After editing, run:

```text
/flipperino reload
```

`/flipperino filters` prints the file path and the main thresholds.

## Template

```json
{
  "whitelist": [],
  "blacklist": [],
  "minProfit": 0,
  "minProfitPercent": 0,
  "minVolume": 0,
  "maxCost": 0,
  "lbin": true,
  "mod": {
    "justProfit": false,
    "soundOnFlip": true,
    "shortNumbers": false,
    "blockTenSecMsg": false,
    "format": "",
    "chat": true,
    "countdown": false
  },
  "visibility": {
    "cost": true,
    "estProfit": true,
    "lbin": false,
    "slbin": false,
    "medPrice": true,
    "seller": false,
    "volume": true,
    "extraFields": 3,
    "profitPercent": true,
    "sellerOpenBtn": true,
    "lore": false,
    "copySuccessMessage": true,
    "links": true
  },
  "finders": 2,
  "changer": "a0222808-6f3a-4e14-b1a4-dc4435bb8aab",
  "blockHighCompetition": true
}
```

## Filter fields

| Field | Meaning |
| --- | --- |
| `whitelist` | Item ids to allow. Empty means all. |
| `blacklist` | Item ids to reject. |
| `minProfit` | Minimum net profit in coins. |
| `minProfitPercent` | Minimum net margin in percent (`10` = 10%). |
| `minVolume` | Minimum exact-variant sold sales in the 168h window. |
| `maxCost` | Maximum buy price; `0` disables the cap. |
| `lbin` | Use the next-cheapest identical BIN as a resale anchor. |
| `blockHighCompetition` | Reject listings with more than 10 identical active listings. |
| `finders` | Stored finder count from the template (1–8). |

## Alert options

| Field | Meaning |
| --- | --- |
| `mod.justProfit` | Only show positive-profit listings (the engine already does this). |
| `mod.soundOnFlip` | Play the alert sound. |
| `mod.shortNumbers` | Use `1.2M` instead of `1,200,000`. |
| `mod.blockTenSecMsg` | Skip alerts for auctions ending in under 10 seconds. |
| `mod.format` | Optional line template; see placeholders below. |
| `mod.chat` | Send chat alerts. |
| `mod.countdown` | Include time remaining. |

`mod.format` placeholders: `{item}`, `{cost}`, `{profit}`, `{percent}`, `{confidence}`, `{lbin}`,
`{slbin}`, `{med}`, `{volume}`, `{seller}`, `{ends}`. Leave it empty to use the normal layout.

## Visibility

| Field | Meaning |
| --- | --- |
| `cost` | Show the buy price. |
| `estProfit` | Show net profit and the resale price. |
| `lbin` | Show the lowest BIN field. |
| `slbin` | Show the second-lowest BIN field. |
| `medPrice` | Show the median price field. |
| `seller` | Show the seller UUID (truncated). |
| `volume` | Show sold volume. |
| `extraFields` | Maximum optional fields shown (0–8). |
| `profitPercent` | Show margin next to profit. |
| `sellerOpenBtn` | Show the `[View]` action. |
| `links` | Show `[View]`, `[Why]`, and `[Watch]`. |
| `lore` | Reserved for item lore. |
| `copySuccessMessage` | Reserved for copy feedback. |

The general Settings screen edits the common thresholds (`minProfit`, `minProfitPercent`,
`maxCost`, `minVolume`, `extraFields`) and saves them to this file. Everything else is file-only.
