from enum import StrEnum


class Category(StrEnum):
    PET = "PET"
    DUNGEON_WEAPON = "DUNGEON_WEAPON"
    DRILL = "DRILL"
    MINING_ARMOR = "MINING_ARMOR"
    FORAGING_TOOL = "FORAGING_TOOL"
    FORAGING_ARMOR = "FORAGING_ARMOR"
    FISHING = "FISHING"
    ACCESSORY = "ACCESSORY"
    UNKNOWN = "UNKNOWN"


# Weapon ids whose stat/enchant/scroll composition drives price.
DUNGEON_WEAPON_IDS: frozenset[str] = frozenset(
    {
        "HYPERION",
        "VALKYRIE",
        "ASTRAEA",
        "SCYLLA",
        "NECRON_BLADE",
        "TERMINATOR",
        "JUJU_SHORTBOW",
        "DARK_CLAYMORE",
        "GIANTS_SWORD",
        "SHADOW_FURY",
        "STARRED_SHADOW_FURY",
        "LIVID_DAGGER",
        "FELTHORN_REAPER",
        "BOUQUET_OF_LIES",
        "SPIRIT_SWORD",
        "BONZO_STAFF",
    }
)

# Accessories are the highest-volume family on the auction house. Match the id suffix first so
# items such as MINERAL_TALISMAN are not swallowed by the mining-armor prefixes.
ACCESSORY_SUFFIXES: tuple[str, ...] = (
    "_TALISMAN",
    "_RING",
    "_ARTIFACT",
    "_RELIC",
    "_NECKLACE",
    "_CLOAK",
    "_BELT",
    "_GLOVES",
    "_BRACELET",
    "_CHARM",
)
ACCESSORY_NAME_WORDS: tuple[str, ...] = (
    "TALISMAN",
    "RING",
    "ARTIFACT",
    "RELIC",
    "NECKLACE",
    "CLOAK",
    "BELT",
    "GLOVES",
    "BRACELET",
    "CHARM",
)
ACCESSORY_IDS: frozenset[str] = frozenset({"DWARVEN_METAL"})

DRILL_IDS: frozenset[str] = frozenset(
    {
        "GEMSTONE_GAUNTLET",
        "TITANIUM_GAUNTLET",
        "MITHRIL_GAUNTLET",
        "GLOWSTONE_GAUNTLET",
        "VANQUISHED_GLOWSTONE_GAUNTLET",
        "PICKONIMBUS",
        "JUNGLE_PICKAXE",
        "LAPIS_PICKAXE",
        "RUSTY_TITANIUM_PICKAXE",
        "DIAMOND_PICKAXE",
    }
)

MINING_ARMOR_PREFIXES: tuple[str, ...] = (
    "TANK_MINER_",
    "MINER_",
    "MINERAL_",
    "GLOSSY_MINERAL_",
    "HARDENED_DIAMOND_",
    "ARMOR_OF_YOG_",
    "DIVAN_",
    "GLACITE_",
    "HEAT_",
    "FLAME_BREAKER_",
    "EMBER_",
    "GOBLIN_",
    "CRYSTAL_",
)

FORAGING_TOOL_IDS: frozenset[str] = frozenset(
    {
        "TREECAPITATOR_AXE",
        "JUNGLE_AXE",
        "SWEET_AXE",
        "ROOKIE_AXE",
        "PROMISING_AXE",
        "EFFICIENT_AXE",
        "NEX_TITANUM",
        "VENATOR_GENESIS",
    }
)

FORAGING_ARMOR_PREFIXES: tuple[str, ...] = (
    "GROWTH_",
    "MASTIFF_",
    "SPEEDSTER_",
    "YOUNG_DRAGON_",
    "RABBIT_",
    "FIG_",
)

FISHING_IDS: frozenset[str] = frozenset(
    {
        "ROD_OF_THE_SEA",
        "LEGEND_ROD",
        "MAGMA_ROD",
        "INFERNO_ROD",
        "HELLFIRE_ROD",
        "SHINY_ROD",
        "AUGER_ROD",
        "YETI_ROD",
        "FARMER_ROD",
    }
)

FISHING_PREFIXES: tuple[str, ...] = (
    "SHARK_SCALE_",
    "DIVER_",
    "ANGLER_",
    "SPONGE_",
    "SALMON_",
    "SQUID_",
)


def classify(item_id: str, *, has_pet_info: bool, display_name: str = "") -> Category:
    """Classify an item by id, falling back to the display name for opaque ids.

    Display names are only a fallback: ids are stable join keys, but some families (notably
    accessories) ship ids that do not describe the item.
    """

    name = (display_name or "").upper()

    if has_pet_info or item_id == "PET":
        return Category.PET
    if item_id in DUNGEON_WEAPON_IDS:
        return Category.DUNGEON_WEAPON
    if _is_accessory(item_id, name):
        return Category.ACCESSORY
    if _is_drill(item_id, name):
        return Category.DRILL
    if _is_foraging_tool(item_id, name):
        return Category.FORAGING_TOOL
    if _is_foraging_armor(item_id, name):
        return Category.FORAGING_ARMOR
    if _is_fishing(item_id, name):
        return Category.FISHING
    if item_id.startswith(MINING_ARMOR_PREFIXES):
        return Category.MINING_ARMOR
    return Category.UNKNOWN


def _is_accessory(item_id: str, name: str) -> bool:
    if item_id in ACCESSORY_IDS or item_id.endswith(ACCESSORY_SUFFIXES):
        return True
    if "MINION SKIN" in name:
        return False
    return any(word in name for word in ACCESSORY_NAME_WORDS)


def _is_drill(item_id: str, name: str) -> bool:
    if "DRILL ENGINE" in name or item_id.endswith("_DRILL_ENGINE"):
        return False
    if item_id in DRILL_IDS:
        return True
    return "DRILL" in item_id or "PICKAXE" in item_id


def _is_foraging_tool(item_id: str, name: str) -> bool:
    if item_id in FORAGING_TOOL_IDS:
        return True
    return "HUNTAXE" in name or "TREECAPITATOR" in name


def _is_foraging_armor(item_id: str, name: str) -> bool:
    if item_id.startswith(FORAGING_ARMOR_PREFIXES):
        return True
    return any(word in name for word in ("MASTIFF", "SPEEDSTER", "GROWTH ARMOR"))


def _is_fishing(item_id: str, name: str) -> bool:
    if item_id in FISHING_IDS or item_id.startswith(FISHING_PREFIXES):
        return True
    return any(
        word in name
        for word in ("ROD OF THE SEA", "ROD OF LEGENDS", "AUGER ROD", "YETI ROD")
    )
