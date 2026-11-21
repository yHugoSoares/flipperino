import pytest

from flipperino.normalizer.categories import Category
from flipperino.normalizer.nbt import DecodedItem, NormalizationError
from flipperino.normalizer.parser import normalize_item
from tests.fixtures_loader import load_sample


def test_normalizes_hyperion() -> None:
    sample = load_sample("weapon")
    features = normalize_item(sample.decoded, tier=sample.tier, fallback_name=sample.item_name)

    assert features.category is Category.DUNGEON_WEAPON
    assert features.item_id == "HYPERION"
    assert features.tier == "MYTHIC"
    assert features.reforge == "heroic"
    assert features.stars == 5
    assert features.hot_potato_count == 15
    assert features.recombobulated is True
    assert features.enchantments["ultimate_chimera"] == 5
    assert features.enchantments["giant_killer"] == 7
    assert features.power_ability_scroll == "SAPPHIRE_POWER_SCROLL"
    assert features.art_of_war_count == 1
    assert len(features.ability_scrolls) == 3
    assert "WITHER_SHIELD_SCROLL" in features.ability_scrolls


def test_normalizes_pet_with_level_and_held_item() -> None:
    sample = load_sample("pet")
    features = normalize_item(sample.decoded, tier=sample.tier, fallback_name=sample.item_name)

    assert features.category is Category.PET
    assert features.tier == "RARE"
    assert features.pet is not None
    assert features.pet.pet_type == "MOSQUITO"
    assert features.pet.level == 94
    assert features.pet.held_item == "PET_ITEM_FARMING_SKILL_BOOST_EPIC"
    assert features.pet.candy_used == 0


def test_normalizes_gemmed_dungeon_armor() -> None:
    sample = load_sample("armor")
    features = normalize_item(sample.decoded, tier=sample.tier, fallback_name=sample.item_name)

    assert features.category is Category.DUNGEON_ARMOR
    assert features.item_id == "SPEED_WITHER_BOOTS"
    assert features.stars == 5
    assert features.recombobulated is True
    assert features.gems
    assert features.unlocked_gem_slots
    assert all(gem.quality for gem in features.gems)


def test_unknown_item_is_marked_unknown() -> None:
    decoded = DecodedItem(
        item_id="ASPECT_OF_THE_END",
        stack_id="minecraft:iron_sword",
        extra_attributes={},
        display_name="Aspect of the End",
        lore=(),
    )

    features = normalize_item(decoded, tier="RARE", fallback_name="Aspect of the End")

    assert features.category is Category.UNKNOWN
    assert features.item_id == "ASPECT_OF_THE_END"


def test_pet_level_falls_back_to_auction_name() -> None:
    decoded = DecodedItem(
        item_id="PET",
        stack_id="minecraft:player_head",
        extra_attributes={
            "petInfo": '{"type":"TIGER","tier":"LEGENDARY","heldItem":null,"candyUsed":2}'
        },
        display_name=None,
        lore=(),
    )

    features = normalize_item(decoded, tier="LEGENDARY", fallback_name="[Lvl 42] Tiger")

    assert features.pet is not None
    assert features.pet.level == 42
    assert features.pet.candy_used == 2


def test_malformed_pet_info_raises() -> None:
    decoded = DecodedItem(
        item_id="PET",
        stack_id="minecraft:player_head",
        extra_attributes={"petInfo": "{not json"},
        display_name="[Lvl 1] Tiger",
        lore=(),
    )

    with pytest.raises(NormalizationError, match="petInfo"):
        normalize_item(decoded, tier="RARE", fallback_name="[Lvl 1] Tiger")
