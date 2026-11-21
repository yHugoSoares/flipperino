from flipperino.normalizer.categories import Category
from flipperino.normalizer.features import ItemFeatures, canonical_json, compute_feature_hash


def _features() -> ItemFeatures:
    return ItemFeatures(
        item_id="HYPERION",
        category=Category.DUNGEON_WEAPON,
        tier="MYTHIC",
        reforge="heroic",
        stars=5,
        enchantments={"sharpness": 5, "ultimate_wise": 5},
        hot_potato_count=10,
        recombobulated=True,
    )


def test_hash_is_deterministic_and_short() -> None:
    first = compute_feature_hash(_features())
    second = compute_feature_hash(_features())

    assert first == second
    assert len(first) == 32
    assert all(character in "0123456789abcdef" for character in first)


def test_hash_changes_with_price_relevant_property() -> None:
    base = _features()
    more_stars = base.model_copy(update={"stars": 6})
    different_enchant = base.model_copy(update={"enchantments": {"sharpness": 6}})

    assert compute_feature_hash(base) != compute_feature_hash(more_stars)
    assert compute_feature_hash(base) != compute_feature_hash(different_enchant)


def test_canonical_json_sorts_keys_and_uses_enum_values() -> None:
    payload = canonical_json(_features())

    assert '"category":"DUNGEON_WEAPON"' in payload
    assert payload.startswith('{"ability_scrolls"')
