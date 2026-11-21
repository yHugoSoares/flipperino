package com.flipperino.market;

import java.util.Set;

/** Item-id classification shared by the standalone scanner. */
public final class LocalCategories {
    public static final String PET = "PET";
    public static final String DUNGEON_WEAPON = "DUNGEON_WEAPON";
    public static final String DUNGEON_ARMOR = "DUNGEON_ARMOR";

    private static final Set<String> WEAPONS = Set.of(
            "HYPERION", "VALKYRIE", "ASTRAEA", "SCYLLA", "NECRON_BLADE",
            "TERMINATOR", "JUJU_SHORTBOW", "DARK_CLAYMORE", "GIANTS_SWORD",
            "SHADOW_FURY", "STARRED_SHADOW_FURY", "LIVID_DAGGER", "FELTHORN_REAPER",
            "BOUQUET_OF_LIES", "SPIRIT_SWORD", "BONZO_STAFF");

    private static final String[] ARMOR_PREFIXES = {
            "POWER_WITHER_", "SPEED_WITHER_", "WISE_WITHER_", "TANK_WITHER_",
            "SKELETON_MASTER_", "SKELETON_LORD_", "SHADOW_ASSASSIN_", "ADAPTIVE_",
            "ZOMBIE_KNIGHT_", "ZOMBIE_SOLDIER_", "ZOMBIE_COMMANDER_", "ROTTEN_",
            "HEAVY_", "SNIPER_", "MERCENARY_", "SKELETOR_", "CRYPT_"
    };

    private static final Set<String> ARMOR_IDS = Set.of(
            "WITHER_HELMET", "WITHER_CHESTPLATE", "WITHER_LEGGINGS", "WITHER_BOOTS",
            "REAPER_MASK", "BONZO_MASK", "SPIRIT_MASK");

    private LocalCategories() {
    }

    public static String classify(String itemId, boolean hasPetInfo) {
        if (hasPetInfo || "PET".equals(itemId)) {
            return PET;
        }
        if (WEAPONS.contains(itemId)) {
            return DUNGEON_WEAPON;
        }
        if (ARMOR_IDS.contains(itemId)) {
            return DUNGEON_ARMOR;
        }
        for (String prefix : ARMOR_PREFIXES) {
            if (itemId.startsWith(prefix)) {
                return DUNGEON_ARMOR;
            }
        }
        return null;
    }
}
