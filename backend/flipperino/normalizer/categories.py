from enum import StrEnum


class Category(StrEnum):
    PET = "PET"
    DUNGEON_WEAPON = "DUNGEON_WEAPON"
    DUNGEON_ARMOR = "DUNGEON_ARMOR"
    UNKNOWN = "UNKNOWN"


# Curated starter set: items whose stat/enchant/scroll composition drives price.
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

DUNGEON_ARMOR_PREFIXES: tuple[str, ...] = (
    "POWER_WITHER_",  # Necron
    "SPEED_WITHER_",  # Maxor
    "WISE_WITHER_",  # Storm
    "TANK_WITHER_",  # Goldor
    "SKELETON_MASTER_",
    "SKELETON_LORD_",
    "SHADOW_ASSASSIN_",
    "ADAPTIVE_",
    "ZOMBIE_KNIGHT_",
    "ZOMBIE_SOLDIER_",
    "ZOMBIE_COMMANDER_",
    "ROTTEN_",
    "HEAVY_",
    "SNIPER_",
    "MERCENARY_",
    "SKELETOR_",
    "CRYPT_",
)

DUNGEON_ARMOR_IDS: frozenset[str] = frozenset(
    {
        "WITHER_HELMET",
        "WITHER_CHESTPLATE",
        "WITHER_LEGGINGS",
        "WITHER_BOOTS",
        "REAPER_MASK",
        "BONZO_MASK",
        "SPIRIT_MASK",
    }
)


def classify(item_id: str, *, has_pet_info: bool) -> Category:
    """Classify an item by its SkyBlock id, never by its display name.

    Display names change with reforge, stars, and color codes; ids are stable join keys.
    """

    if has_pet_info or item_id == "PET":
        return Category.PET
    if item_id in DUNGEON_WEAPON_IDS:
        return Category.DUNGEON_WEAPON
    if item_id in DUNGEON_ARMOR_IDS or item_id.startswith(DUNGEON_ARMOR_PREFIXES):
        return Category.DUNGEON_ARMOR
    return Category.UNKNOWN
