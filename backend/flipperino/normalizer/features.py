import hashlib
import json

from pydantic import BaseModel, ConfigDict, Field

from .categories import Category

NORMALIZER_VERSION = "1"
HASH_LENGTH = 32


class GemFeature(BaseModel):
    model_config = ConfigDict(extra="forbid")

    slot: str
    gem: str
    quality: str


class PetFeatures(BaseModel):
    model_config = ConfigDict(extra="forbid")

    pet_type: str
    tier: str
    level: int | None = None
    held_item: str | None = None
    candy_used: int = 0


class ItemFeatures(BaseModel):
    """Canonical, price-relevant properties of one SkyBlock item.

    Presentation fields (display name, lore, NBT uuid/timestamp) are deliberately excluded so
    identical items hash together. Progress/cosmetic counters are excluded in v1 and noted in
    docs/normalizer.md.
    """

    model_config = ConfigDict(extra="forbid")

    item_id: str
    category: Category
    tier: str | None = None

    # Shared equipment modifiers
    reforge: str | None = None
    stars: int = 0
    dungeon_item_level: int | None = None
    enchantments: dict[str, int] = Field(default_factory=dict)
    hot_potato_count: int = 0
    recombobulated: bool = False
    gems: list[GemFeature] = Field(default_factory=list)
    unlocked_gem_slots: list[str] = Field(default_factory=list)
    ability_scrolls: list[str] = Field(default_factory=list)
    power_ability_scroll: str | None = None
    art_of_war_count: int = 0
    etherwarp: bool = False
    tuned_transmission: int | None = None
    stats_book: int | None = None
    attributes: dict[str, int] = Field(default_factory=dict)
    base_stat_boost_percentage: int | None = None
    item_tier: int | None = None
    art_of_peace: bool = False
    skin: str | None = None
    dye: str | None = None
    is_shiny: bool = False

    # Pets
    pet: PetFeatures | None = None


def canonical_json(features: ItemFeatures) -> str:
    return json.dumps(
        features.model_dump(mode="json"),
        sort_keys=True,
        separators=(",", ":"),
        ensure_ascii=False,
    )


def compute_feature_hash(features: ItemFeatures) -> str:
    payload = f"{NORMALIZER_VERSION}|{canonical_json(features)}"
    return hashlib.sha256(payload.encode("utf-8")).hexdigest()[:HASH_LENGTH]
