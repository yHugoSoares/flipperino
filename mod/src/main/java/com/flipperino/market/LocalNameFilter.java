package com.flipperino.market;

import java.util.List;

/** Cheap name pre-filter before the expensive NBT decode. */
public final class LocalNameFilter {
    private static final List<String> WEAPON_NAMES = List.of(
            "Hyperion", "Valkyrie", "Astraea", "Scylla", "Necron's Blade",
            "Terminator", "Juju", "Dark Claymore", "Giant's Sword", "Shadow Fury",
            "Livid Dagger", "Felthorn", "Bouquet of Lies", "Spirit Sword", "Bonzo Staff");

    private static final List<String> FAMILY_NAMES = List.of(
            // Drills and mining tools
            "Drill", "Pickonimbus", "Gauntlet", "Pickaxe",
            // Mining armor
            "Miner", "Mineral", "Yog", "Divan", "Glacite", "Heat",
            "Flame Breaker", "Ember", "Goblin", "Crystal",
            // Foraging
            "Treecapitator", "Axe", "Huntaxe", "Growth", "Mastiff", "Speedster",
            "Young Dragon", "Rabbit", "Fig",
            // Fishing
            "Rod of the Sea", "Rod of Legends", "Auger Rod", "Yeti Rod",
            "Magma Rod", "Inferno Rod", "Hellfire Rod", "Shark Scale", "Diver",
            "Angler", "Sponge", "Salmon", "Squid",
            // Accessories
            "Talisman", "Ring", "Artifact", "Relic", "Necklace", "Cloak",
            "Belt", "Gloves", "Bracelet", "Charm");

    private LocalNameFilter() {
    }

    public static boolean candidate(String itemName, String category) {
        if (itemName == null || itemName.isBlank()) {
            return false;
        }
        if (itemName.contains("[Lvl ")) {
            return true;
        }
        if ("accessories".equalsIgnoreCase(category)) {
            return true;
        }
        if ("weapon".equalsIgnoreCase(category)) {
            return containsAny(itemName, WEAPON_NAMES) || containsAny(itemName, FAMILY_NAMES);
        }
        return containsAny(itemName, FAMILY_NAMES);
    }

    private static boolean containsAny(String value, List<String> names) {
        for (String name : names) {
            if (value.contains(name)) {
                return true;
            }
        }
        return false;
    }
}
