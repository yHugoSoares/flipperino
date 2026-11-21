import json
import re
from typing import Any

from .categories import Category, classify
from .features import GemFeature, ItemFeatures, PetFeatures
from .nbt import DecodedItem, NormalizationError

_LEVEL_PATTERN = re.compile(r"\[Lvl\s+(\d+)\]")


def normalize_item(
    decoded: DecodedItem,
    *,
    tier: str | None,
    fallback_name: str,
) -> ItemFeatures:
    """Turn a decoded item into canonical features.

    Unknown items are still returned (category UNKNOWN) so the pipeline can mark them processed
    once instead of re-decoding them every cycle.
    """

    normalized_tier = (tier or "").strip().upper() or None
    has_pet_info = "petInfo" in decoded.extra_attributes
    category = classify(
        decoded.item_id,
        has_pet_info=has_pet_info,
        display_name=decoded.display_name or fallback_name,
    )

    if category is Category.PET:
        return _pet_features(decoded, normalized_tier, fallback_name)
    if category is not Category.UNKNOWN:
        return _equipment_features(decoded, category, normalized_tier)
    return ItemFeatures(
        item_id=decoded.item_id or "UNKNOWN",
        category=Category.UNKNOWN,
        tier=normalized_tier,
    )


def _pet_features(
    decoded: DecodedItem,
    normalized_tier: str | None,
    fallback_name: str,
) -> ItemFeatures:
    raw_info = decoded.extra_attributes.get("petInfo")
    info: dict[str, Any]
    if isinstance(raw_info, str):
        try:
            parsed = json.loads(raw_info)
        except ValueError as exc:
            raise NormalizationError("petInfo is not valid JSON") from exc
        if not isinstance(parsed, dict):
            raise NormalizationError("petInfo is not an object")
        info = parsed
    elif isinstance(raw_info, dict):
        info = raw_info
    else:
        raise NormalizationError("petInfo is missing")

    pet_type = _optional_str(info.get("type"))
    if pet_type is None:
        raise NormalizationError("petInfo has no type")

    pet_tier = (_optional_str(info.get("tier")) or normalized_tier or "").upper()
    level = _extract_level(decoded.display_name) or _extract_level(fallback_name)
    held_item = _optional_str(info.get("heldItem"))
    candy_used = _as_int(info.get("candyUsed"), 0)

    return ItemFeatures(
        item_id=decoded.item_id or "PET",
        category=Category.PET,
        tier=pet_tier or None,
        pet=PetFeatures(
            pet_type=pet_type.upper(),
            tier=pet_tier,
            level=level,
            held_item=held_item.upper() if held_item else None,
            candy_used=candy_used,
        ),
    )


def _equipment_features(
    decoded: DecodedItem,
    category: Category,
    normalized_tier: str | None,
) -> ItemFeatures:
    extra = decoded.extra_attributes
    gems, unlocked_slots = _normalize_gems(extra.get("gems"))

    return ItemFeatures(
        item_id=decoded.item_id,
        category=category,
        tier=normalized_tier,
        reforge=_optional_str(extra.get("modifier")),
        stars=_as_int(extra.get("upgrade_level"), 0),
        dungeon_item_level=_int_or_none(extra.get("dungeon_item_level")),
        enchantments=_sorted_int_map(extra.get("enchantments")),
        hot_potato_count=_as_int(extra.get("hot_potato_count"), 0),
        recombobulated=_as_int(extra.get("rarity_upgrades"), 0) > 0,
        gems=gems,
        unlocked_gem_slots=unlocked_slots,
        ability_scrolls=_string_list(extra.get("ability_scroll")),
        power_ability_scroll=_optional_str(extra.get("power_ability_scroll")),
        art_of_war_count=_as_int(extra.get("art_of_war_count"), 0),
        etherwarp=_as_bool(extra.get("ethermerge")),
        tuned_transmission=_int_or_none(extra.get("tuned_transmission")),
        stats_book=_int_or_none(extra.get("stats_book")),
        attributes=_sorted_int_map(extra.get("attributes")),
        base_stat_boost_percentage=_int_or_none(extra.get("baseStatBoostPercentage")),
        item_tier=_int_or_none(extra.get("item_tier")),
        art_of_peace=_as_bool(extra.get("artOfPeaceApplied")),
        skin=_optional_str(extra.get("skin")),
        dye=_optional_str(extra.get("dye_item")),
        is_shiny=_as_bool(extra.get("is_shiny")),
    )


def _normalize_gems(value: Any) -> tuple[list[GemFeature], list[str]]:
    if not isinstance(value, dict):
        return [], []

    unlocked = _string_list(value.get("unlocked_slots"))
    gems: dict[str, GemFeature] = {}
    for raw_slot, detail in value.items():
        slot = str(raw_slot)
        if slot == "unlocked_slots" or slot.endswith("_gem"):
            continue
        gem_type = _optional_str(value.get(f"{slot}_gem")) or slot.split("_")[0]
        quality = ""
        if isinstance(detail, dict):
            quality = _optional_str(detail.get("quality")) or ""
        elif detail is not None:
            quality = str(detail)
        gems[slot] = GemFeature(slot=slot, gem=gem_type, quality=quality)

    return [gems[slot] for slot in sorted(gems)], unlocked


def _extract_level(name: str | None) -> int | None:
    if not name:
        return None
    match = _LEVEL_PATTERN.search(name)
    return int(match.group(1)) if match else None


def _optional_str(value: Any) -> str | None:
    if value is None:
        return None
    text = str(value).strip()
    return text or None


def _as_int(value: Any, default: int) -> int:
    if isinstance(value, bool):
        return int(value)
    if isinstance(value, (int, float)):
        return int(value)
    try:
        return int(str(value))
    except (TypeError, ValueError):
        return default


def _int_or_none(value: Any) -> int | None:
    if value is None:
        return None
    try:
        return int(value)
    except (TypeError, ValueError):
        return None


def _as_bool(value: Any) -> bool:
    if isinstance(value, bool):
        return value
    if isinstance(value, (int, float)):
        return value != 0
    if isinstance(value, str):
        return value.strip().lower() in {"1", "true", "yes"}
    return False


def _sorted_int_map(value: Any) -> dict[str, int]:
    if not isinstance(value, dict):
        return {}
    parsed: dict[str, int] = {}
    for key, item in value.items():
        number = _int_or_none(item)
        if number is not None:
            parsed[str(key)] = number
    return dict(sorted(parsed.items()))


def _string_list(value: Any) -> list[str]:
    if not isinstance(value, list):
        return []
    return sorted({str(item) for item in value if item is not None and str(item).strip()})


__all__ = ["normalize_item"]
