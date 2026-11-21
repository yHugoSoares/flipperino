package com.flipperino.market;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class LocalCategoriesTest {
    @Test
    void classifiesNewTradeFamilies() {
        assertEquals(LocalCategories.DRILL, LocalCategories.classify("TITANIUM_DRILL_3", false));
        assertEquals(LocalCategories.DRILL, LocalCategories.classify("GEMSTONE_GAUNTLET", false));
        assertEquals(LocalCategories.MINING_ARMOR,
                LocalCategories.classify("DIVAN_HELMET", false));
        assertEquals(LocalCategories.MINING_ARMOR,
                LocalCategories.classify("TANK_MINER_HELMET", false, "Miner Helmet"));
        assertEquals(LocalCategories.FORAGING_TOOL,
                LocalCategories.classify("TREECAPITATOR_AXE", false));
        assertEquals(LocalCategories.FORAGING_ARMOR,
                LocalCategories.classify("MASTIFF_BOOTS", false));
        assertEquals(LocalCategories.FISHING, LocalCategories.classify("ROD_OF_THE_SEA", false));
        assertEquals(LocalCategories.ACCESSORY,
                LocalCategories.classify("WOLF_TALISMAN", false));
        assertEquals(LocalCategories.ACCESSORY,
                LocalCategories.classify("DWARVEN_METAL", false, "Dwarven Metal Talisman"));
    }

    @Test
    void accessoryWinsOverMiningArmorPrefixes() {
        assertEquals(LocalCategories.ACCESSORY,
                LocalCategories.classify("MINERAL_TALISMAN", false, "Mineral Talisman"));
    }

    @Test
    void drillPartsAreNotDrills() {
        assertNull(LocalCategories.classify(
                "MITHRIL_DRILL_ENGINE", false, "Mithril-Plated Drill Engine"));
    }

    @Test
    void dungeonArmorIsExcluded() {
        assertNull(LocalCategories.classify(
                "SKELETON_MASTER_CHESTPLATE", false));
        assertNull(LocalCategories.classify("SPEED_WITHER_BOOTS", false));
        assertNull(LocalCategories.classify("SHADOW_ASSASSIN_BOOTS", false));
    }

    @Test
    void petsAndWeaponsStaySupported() {
        assertEquals(LocalCategories.PET, LocalCategories.classify("PET", false));
        assertEquals(LocalCategories.DUNGEON_WEAPON,
                LocalCategories.classify("HYPERION", false));
    }
}
