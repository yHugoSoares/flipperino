from typing import Any

from ..normalizer.features import ItemFeatures

# Weights sum to 1.0. Exact matches score 1.0; a missing optional field on both sides is neutral.
_EQUIPMENT_WEIGHTS: dict[str, float] = {
    "stars": 0.18,
    "reforge": 0.08,
    "tier": 0.10,
    "enchantments": 0.22,
    "gems": 0.10,
    "hot_potato": 0.06,
    "recombobulated": 0.04,
    "scrolls": 0.10,
    "attributes": 0.05,
    "quality": 0.05,
    "misc": 0.02,
}

_PET_WEIGHTS: dict[str, float] = {
    "type": 0.30,
    "tier": 0.20,
    "level": 0.25,
    "held_item": 0.20,
    "candy": 0.05,
}


def similarity(left: ItemFeatures, right: ItemFeatures) -> float | None:
    """Return a 0..1 similarity score, or None when the items are not comparable.

    The item id is a hard gate: two different items never share a price cohort. Pets additionally
    require the same pet type. Everything else contributes a weighted, explainable score.
    """

    if left.item_id != right.item_id or left.category != right.category:
        return None
    if left.category.value == "PET":
        return _pet_similarity(left, right)
    return _equipment_similarity(left, right)


def _equipment_similarity(left: ItemFeatures, right: ItemFeatures) -> float:
    components = {
        "stars": _closeness(left.stars, right.stars, 10),
        "reforge": _equal(left.reforge, right.reforge),
        "tier": _equal(left.tier, right.tier),
        "enchantments": _dict_similarity(left.enchantments, right.enchantments),
        "gems": _jaccard(_gem_entries(left), _gem_entries(right)),
        "hot_potato": _closeness(left.hot_potato_count, right.hot_potato_count, 15),
        "recombobulated": _equal(left.recombobulated, right.recombobulated),
        "scrolls": _jaccard(_scroll_entries(left), _scroll_entries(right)),
        "attributes": _dict_similarity(left.attributes, right.attributes),
        "quality": _quality_similarity(left, right),
        "misc": _misc_similarity(left, right),
    }
    return _weighted(_EQUIPMENT_WEIGHTS, components)


def _pet_similarity(left: ItemFeatures, right: ItemFeatures) -> float | None:
    if left.pet is None or right.pet is None:
        return None
    if left.pet.pet_type != right.pet.pet_type:
        return None

    components = {
        "type": 1.0,
        "tier": _equal(left.pet.tier, right.pet.tier),
        "level": _optional_closeness(left.pet.level, right.pet.level, 200),
        "held_item": _equal(left.pet.held_item, right.pet.held_item),
        "candy": _equal(left.pet.candy_used, right.pet.candy_used),
    }
    return _weighted(_PET_WEIGHTS, components)


def _weighted(weights: dict[str, float], components: dict[str, float]) -> float:
    total = sum(weights[name] * components.get(name, 0.0) for name in weights)
    return max(0.0, min(1.0, total))


def _closeness(left: int, right: int, span: int) -> float:
    return max(0.0, 1.0 - abs(left - right) / span)


def _optional_closeness(left: int | None, right: int | None, span: int) -> float:
    if left is None and right is None:
        return 1.0
    if left is None or right is None:
        return 0.5
    return _closeness(left, right, span)


def _equal(left: Any, right: Any) -> float:
    return 1.0 if left == right else 0.0


def _dict_similarity(left: dict[str, int], right: dict[str, int]) -> float:
    keys = set(left) | set(right)
    if not keys:
        return 1.0
    denominator = sum(max(left.get(key, 0), right.get(key, 0), 1) for key in keys)
    difference = sum(abs(left.get(key, 0) - right.get(key, 0)) for key in keys)
    return max(0.0, 1.0 - difference / denominator)


def _jaccard(left: set[tuple[str, ...]], right: set[tuple[str, ...]]) -> float:
    if not left and not right:
        return 1.0
    union = left | right
    return len(left & right) / len(union) if union else 1.0


def _gem_entries(features: ItemFeatures) -> set[tuple[str, ...]]:
    entries: set[tuple[str, ...]] = {(gem.slot, gem.gem, gem.quality) for gem in features.gems}
    entries |= {("unlocked", slot, "") for slot in features.unlocked_gem_slots}
    return entries


def _scroll_entries(features: ItemFeatures) -> set[tuple[str, ...]]:
    entries: set[tuple[str, ...]] = {("scroll", scroll) for scroll in features.ability_scrolls}
    if features.power_ability_scroll:
        entries.add(("power", features.power_ability_scroll))
    return entries


def _quality_similarity(left: ItemFeatures, right: ItemFeatures) -> float:
    scores = [
        _optional_closeness(left.item_tier, right.item_tier, 10),
        _optional_closeness(
            left.base_stat_boost_percentage,
            right.base_stat_boost_percentage,
            50,
        ),
        _optional_closeness(left.dungeon_item_level, right.dungeon_item_level, 10),
    ]
    return sum(scores) / len(scores)


def _misc_similarity(left: ItemFeatures, right: ItemFeatures) -> float:
    scores = [
        _optional_equal(left.skin, right.skin),
        _optional_equal(left.dye, right.dye),
        _equal(left.is_shiny, right.is_shiny),
        _closeness(left.art_of_war_count, right.art_of_war_count, 10),
        _equal(left.etherwarp, right.etherwarp),
        _optional_closeness(left.tuned_transmission, right.tuned_transmission, 10),
        _optional_closeness(left.stats_book, right.stats_book, 100_000),
        _equal(left.art_of_peace, right.art_of_peace),
    ]
    return sum(scores) / len(scores)


def _optional_equal(left: str | None, right: str | None) -> float:
    if left is None and right is None:
        return 1.0
    return 1.0 if left == right else 0.0
