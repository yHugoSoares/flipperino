package com.flipperino.market;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LocalNameFilterTest {
    @Test
    void acceptsPetNames() {
        assertTrue(LocalNameFilter.candidate("[Lvl 94] Mosquito", "misc"));
    }

    @Test
    void acceptsKnownWeaponsAndNewFamilies() {
        assertTrue(LocalNameFilter.candidate("Heroic Hyperion ✪✪✪✪✪", "weapon"));
        assertTrue(LocalNameFilter.candidate("Withered Giant's Sword", "weapon"));
        assertTrue(LocalNameFilter.candidate("Fleet Titanium Drill DR-X555", "misc"));
        assertTrue(LocalNameFilter.candidate("Jaded Chestplate of Divan", "armor"));
        assertTrue(LocalNameFilter.candidate("Treecapitator Axe", "misc"));
        assertTrue(LocalNameFilter.candidate("Lucky Rod of the Sea", "misc"));
        assertTrue(LocalNameFilter.candidate("Wolf Talisman", "accessories"));
    }

    @Test
    void rejectsUnrelatedItemsBeforeNbtDecode() {
        assertFalse(LocalNameFilter.candidate("Enchanted Golden Apple", "consumables"));
        assertFalse(LocalNameFilter.candidate("Dirt", "misc"));
        assertFalse(LocalNameFilter.candidate("Aspect of the End", "weapon"));
        assertFalse(LocalNameFilter.candidate("Ancient Maxor's Boots ✪✪✪✪✪", "armor"));
        assertFalse(LocalNameFilter.candidate("", "armor"));
    }
}
