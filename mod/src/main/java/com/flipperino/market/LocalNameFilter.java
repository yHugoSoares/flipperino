package com.flipperino.market;

/** Cheap name pre-filter before the expensive NBT decode. */
public final class LocalNameFilter {
    private static final String[] WEAPON_NAMES = {
            "Hyperion", "Valkyrie", "Astraea", "Scylla", "Necron's Blade",
            "Terminator", "Juju", "Dark Claymore", "Giant's Sword", "Shadow Fury",
            "Livid Dagger", "Felthorn", "Bouquet of Lies", "Spirit Sword", "Bonzo Staff"
    };

    private static final String[] ARMOR_NAMES = {
            "Necron", "Maxor", "Storm", "Goldor", "Wither", "Skeleton Master",
            "Skeleton Lord", "Shadow Assassin", "Adaptive", "Zombie Knight",
            "Zombie Soldier", "Zombie Commander", "Rotten", "Heavy", "Sniper",
            "Mercenary", "Skeletor", "Crypt", "Reaper Mask", "Bonzo Mask", "Spirit Mask"
    };

    private LocalNameFilter() {
    }

    public static boolean candidate(String itemName, String category) {
        if (itemName == null || itemName.isBlank()) {
            return false;
        }
        if (itemName.contains("[Lvl ")) {
            return true;
        }
        if ("weapon".equalsIgnoreCase(category)) {
            return containsAny(itemName, WEAPON_NAMES);
        }
        if ("armor".equalsIgnoreCase(category)) {
            return containsAny(itemName, ARMOR_NAMES);
        }
        return false;
    }

    private static boolean containsAny(String value, String[] names) {
        for (String name : names) {
            if (value.contains(name)) {
                return true;
            }
        }
        return false;
    }
}
