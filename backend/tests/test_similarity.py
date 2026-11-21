from flipperino.normalizer.categories import Category
from flipperino.normalizer.features import GemFeature, ItemFeatures, PetFeatures
from flipperino.valuation.similarity import similarity


def _features(**overrides: object) -> ItemFeatures:
    base = ItemFeatures(
        item_id="HYPERION",
        category=Category.DUNGEON_WEAPON,
        tier="MYTHIC",
        reforge="heroic",
        stars=5,
        enchantments={"sharpness": 5, "ultimate_wise": 5},
        hot_potato_count=10,
        recombobulated=True,
        ability_scrolls=["IMPLOSION_SCROLL", "SHADOW_WARP_SCROLL", "WITHER_SHIELD_SCROLL"],
    )
    return base.model_copy(update=overrides)


def _pet(**overrides: object) -> ItemFeatures:
    base = ItemFeatures(
        item_id="PET",
        category=Category.PET,
        tier="LEGENDARY",
        pet=PetFeatures(
            pet_type="GOLDEN_DRAGON",
            tier="LEGENDARY",
            level=100,
            held_item=None,
            candy_used=0,
        ),
    )
    return base.model_copy(update=overrides)


def _score(left: ItemFeatures, right: ItemFeatures) -> float:
    value = similarity(left, right)
    assert value is not None
    return value


def test_identical_items_score_one() -> None:
    assert similarity(_features(), _features()) == 1.0


def test_different_item_ids_are_not_comparable() -> None:
    assert similarity(_features(), _features(item_id="TERMINATOR")) is None


def test_star_and_enchant_differences_lower_the_score() -> None:
    base = _features()
    fewer_stars = _features(stars=3)
    weaker_enchant = _features(enchantments={"sharpness": 2, "ultimate_wise": 5})

    assert 0.0 < _score(base, fewer_stars) < 1.0
    assert 0.0 < _score(base, weaker_enchant) < 1.0
    assert _score(base, weaker_enchant) < _score(base, fewer_stars)


def test_gem_differences_lower_the_score() -> None:
    no_gems = _features()
    gems = _features(
        gems=[GemFeature(slot="COMBAT_0", gem="SAPPHIRE", quality="PERFECT")]
    )

    assert 0.0 < _score(no_gems, gems) < 1.0


def test_pet_type_must_match() -> None:
    dragon = _pet()
    tiger = _pet(
        pet=PetFeatures(
            pet_type="TIGER",
            tier="LEGENDARY",
            level=100,
            held_item=None,
            candy_used=0,
        )
    )

    assert similarity(dragon, tiger) is None


def test_pet_level_and_held_item_affect_similarity() -> None:
    base = _pet()
    lower_level = _pet(
        pet=PetFeatures(
            pet_type="GOLDEN_DRAGON",
            tier="LEGENDARY",
            level=50,
            held_item=None,
            candy_used=0,
        )
    )
    held = _pet(
        pet=PetFeatures(
            pet_type="GOLDEN_DRAGON",
            tier="LEGENDARY",
            level=100,
            held_item="PET_ITEM_TIER_BOOST",
            candy_used=0,
        )
    )

    assert 0.0 < _score(base, lower_level) < 1.0
    assert 0.0 < _score(base, held) < 1.0


def test_cross_category_is_not_comparable() -> None:
    weapon = _features()
    armor = weapon.model_copy(update={"category": Category.DUNGEON_ARMOR})

    assert similarity(weapon, armor) is None
