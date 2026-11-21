# Normalizer

The normalizer turns Hypixel's `item_bytes` payload into canonical, price-relevant features and a
stable feature hash. Comparables join on that hash, not on display names.

## Supported categories

| Category | Detection | Live volume (2026-11-21) |
| --- | --- | --- |
| `PET` | `ExtraAttributes.petInfo` present, or id `PET` | 11,363 |
| `DUNGEON_WEAPON` | Curated id set: Hyperion/Valkyrie/Astraea/Scylla, Terminator, Juju, Dark Claymore, Giant's Sword, Shadow Fury, Livid Dagger, Felthorn, Bouquet of Lies, Spirit Sword, Bonzo Staff, Necron's Blade | 1,240 |
| `ACCESSORY` | Id suffix (`_TALISMAN`, `_RING`, `_ARTIFACT`, `_RELIC`, `_NECKLACE`, `_CLOAK`, `_BELT`, `_GLOVES`, `_BRACELET`, `_CHARM`) or display-name fallback | 16,448 |
| `DRILL` | `DRILL`/`PICKAXE` ids plus Gemstone/Titanium/Mithril/Glowstone gauntlets and Pickonimbus; drill **engines** excluded | 1,941 |
| `MINING_ARMOR` | `TANK_MINER_`, `MINER_`, `MINERAL_`, `GLOSSY_MINERAL_`, `HARDENED_DIAMOND_`, `ARMOR_OF_YOG_`, `DIVAN_`, `GLACITE_`, `HEAT_`, `FLAME_BREAKER_`, `EMBER_`, `GOBLIN_`, `CRYSTAL_` | 4,452 |
| `FORAGING_TOOL` | Treecapitator, Jungle/Sweet/Rookie/Promising/Efficient Axe, Huntaxes | 443 |
| `FORAGING_ARMOR` | `GROWTH_`, `MASTIFF_`, `SPEEDSTER_`, `YOUNG_DRAGON_`, `RABBIT_`, `FIG_` | 1,036 |
| `FISHING` | Rods of the Sea/Legends, Auger/Yeti/Magma/Inferno/Hellfire/Shiny rods, `SHARK_SCALE_`, `DIVER_`, `ANGLER_`, `SPONGE_`, `SALMON_`, `SQUID_` | 1,267 |
| `UNKNOWN` | Anything else, including all dungeon armor (Skeleton Master, Shadow Assassin, Wither sets) | 67,719 |

Ordering matters: accessories are checked before the mining-armor prefixes so `MINERAL_TALISMAN`
is not swallowed by `MINERAL_`.

Dungeon armor was removed after the 7-day report showed weak realized spreads (p75 ≈ 0) and noisy
comparables. See `docs/market-report.md`.

The registries live in `backend/flipperino/normalizer/categories.py`. Adding an item means adding
its id or prefix there, bumping `NORMALIZER_VERSION`, and re-running the normalizer.

## Decoding

`item_bytes` is base64 of a gzip-compressed NBT file. The normalizer:

1. Base64-decodes and gunzips the payload (plain NBT is accepted as a fallback).
2. Reads `i[0].tag.ExtraAttributes`, `display.Name`, and `display.Lore`.
3. Converts NBT tags into plain Python values and strips `§` color codes.
4. Classifies the item by id, never by display name.

Real payloads contain both a legacy `tag` and a `components` section on the stack; the normalizer
reads `tag`, which still carries SkyBlock's `ExtraAttributes`.

## Canonical fields

Shared equipment fields: item id, category, tier, reforge, stars (`upgrade_level`), dungeon item
level, enchantments, hot potato/fuming count, recombobulation, gems, unlocked gem slots, ability
scrolls, power ability scroll, Art of War count, Etherwarp, tuned transmission, stats book,
attributes, dungeon quality (`baseStatBoostPercentage`, `item_tier`), Art of Peace, skin, dye, and
shiny flag.

Pets: pet type, tier, level, held item, and candy used.

Pet level is read from the `[Lvl N]` prefix in the item name. The pet exp curve is not embedded in
v1; if the prefix is missing, `level` is `null` and the pet's comparable cohort is weaker. This is
documented rather than guessed.

## Feature hash

```
feature_hash = sha256("1|" + json.dumps(features, sort_keys=True, separators=(",", ":")))[:32]
```

The version prefix and the `normalizer_version` column work together: bumping the version makes
every auction pending again, then rewrites rows in place. Hash input is deterministic JSON, so key
order never matters.

Deliberately excluded:

- display name and lore (change with reforge, stars, and color codes);
- NBT `uuid`, `timestamp`, per-gem uuids (unique per item);
- progress counters such as kill counts, boss ids, and raffle years;
- auction metadata (price, seller, end time).

Cosmetics that materially change price are included when present (`skin`, `dye_item`,
`is_shiny`). Kill-count style fields are left to a later version so a single number cannot split
otherwise identical items into tiny comparable sets.

## Failure handling

- A malformed payload never stops a batch. The row is stored with `category = UNKNOWN`, an
  `error` string, and the current version, so it is not retried every cycle.
- Unsupported items are stored as `UNKNOWN` for the same reason.
- A code change or parser fix bumps `NORMALIZER_VERSION`; all rows become pending and are
  recomputed with the new hash. Old hashes simply stop receiving new comparables.

## Operations

```bash
python -m flipperino.normalizer --dry-run       # pending count and sample ids
python -m flipperino.normalizer --limit 1000    # one batch
python -m flipperino.normalizer --all           # drain the backlog
```

With `FLIPPERINO_COLLECTOR_ENABLED=true`, the API process runs collector and normalizer
concurrently; each batch is bounded by `FLIPPERINO_NORMALIZER_BATCH_SIZE` (default 1000) and the
loop idles for `FLIPPERINO_NORMALIZER_INTERVAL_SECONDS` when nothing is pending.
