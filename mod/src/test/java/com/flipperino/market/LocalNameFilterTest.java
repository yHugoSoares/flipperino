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
    void acceptsKnownWeaponAndArmorNamesWithReforgesAndStars() {
        assertTrue(LocalNameFilter.candidate("Heroic Hyperion ✪✪✪✪✪", "weapon"));
        assertTrue(LocalNameFilter.candidate("Ancient Maxor's Boots ✪✪✪✪✪", "armor"));
        assertTrue(LocalNameFilter.candidate("Withered Giant's Sword", "weapon"));
    }

    @Test
    void rejectsUnrelatedItemsBeforeNbtDecode() {
        assertFalse(LocalNameFilter.candidate("Enchanted Golden Apple", "consumables"));
        assertFalse(LocalNameFilter.candidate("Dirt", "misc"));
        assertFalse(LocalNameFilter.candidate("Aspect of the End", "weapon"));
        assertFalse(LocalNameFilter.candidate("", "armor"));
    }
}
