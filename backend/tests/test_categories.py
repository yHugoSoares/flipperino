from flipperino.normalizer.categories import Category, classify


def test_dungeon_armor_is_rejected() -> None:
    assert classify("SKELETON_MASTER_CHESTPLATE", has_pet_info=False) is Category.UNKNOWN
    assert classify("SPEED_WITHER_BOOTS", has_pet_info=False) is Category.UNKNOWN
    assert classify("SHADOW_ASSASSIN_BOOTS", has_pet_info=False) is Category.UNKNOWN


def test_classifies_new_trade_families() -> None:
    cases = [
        ("TITANIUM_DRILL_3", "", Category.DRILL),
        ("GEMSTONE_GAUNTLET", "", Category.DRILL),
        ("PICKONIMBUS", "", Category.DRILL),
        ("DIVAN_HELMET", "", Category.MINING_ARMOR),
        ("TANK_MINER_HELMET", "Miner Helmet", Category.MINING_ARMOR),
        ("GLACITE_LEGGINGS", "", Category.MINING_ARMOR),
        ("TREECAPITATOR_AXE", "", Category.FORAGING_TOOL),
        ("NEX_TITANUM", "Prime Huntaxe", Category.FORAGING_TOOL),
        ("MASTIFF_BOOTS", "", Category.FORAGING_ARMOR),
        ("FIG_STRIDERS", "", Category.FORAGING_ARMOR),
        ("ROD_OF_THE_SEA", "", Category.FISHING),
        ("SHARK_SCALE_HELMET", "", Category.FISHING),
        ("WOLF_TALISMAN", "", Category.ACCESSORY),
        ("MINERAL_TALISMAN", "Mineral Talisman", Category.ACCESSORY),
        ("DWARVEN_METAL", "Dwarven Metal Talisman", Category.ACCESSORY),
    ]
    for item_id, name, expected in cases:
        assert classify(item_id, has_pet_info=False, display_name=name) is expected, item_id


def test_drill_parts_are_not_drills() -> None:
    assert (
        classify(
            "MITHRIL_DRILL_ENGINE",
            has_pet_info=False,
            display_name="Mithril-Plated Drill Engine",
        )
        is Category.UNKNOWN
    )


def test_pets_and_dungeon_weapons_stay_supported() -> None:
    assert classify("PET", has_pet_info=False) is Category.PET
    assert classify("HYPERION", has_pet_info=False) is Category.DUNGEON_WEAPON
