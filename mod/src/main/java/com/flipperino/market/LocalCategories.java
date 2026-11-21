package com.flipperino.market;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** Item-id classification shared by the standalone scanner. */
public final class LocalCategories {
    public static final String PET = "PET";
    public static final String DUNGEON_WEAPON = "DUNGEON_WEAPON";
    public static final String DRILL = "DRILL";
    public static final String MINING_ARMOR = "MINING_ARMOR";
    public static final String FORAGING_TOOL = "FORAGING_TOOL";
    public static final String FORAGING_ARMOR = "FORAGING_ARMOR";
    public static final String FISHING = "FISHING";
    public static final String ACCESSORY = "ACCESSORY";

    private static final Pattern COLOR = Pattern.compile("§.");

    private static final Set<String> WEAPONS = Set.of(
            "HYPERION", "VALKYRIE", "ASTRAEA", "SCYLLA", "NECRON_BLADE",
            "TERMINATOR", "JUJU_SHORTBOW", "DARK_CLAYMORE", "GIANTS_SWORD",
            "SHADOW_FURY", "STARRED_SHADOW_FURY", "LIVID_DAGGER", "FELTHORN_REAPER",
            "BOUQUET_OF_LIES", "SPIRIT_SWORD", "BONZO_STAFF");

    private static final List<String> ACCESSORY_SUFFIXES = List.of(
            "_TALISMAN", "_RING", "_ARTIFACT", "_RELIC", "_NECKLACE", "_CLOAK",
            "_BELT", "_GLOVES", "_BRACELET", "_CHARM");
    private static final List<String> ACCESSORY_NAME_WORDS = List.of(
            "TALISMAN", "RING", "ARTIFACT", "RELIC", "NECKLACE", "CLOAK",
            "BELT", "GLOVES", "BRACELET", "CHARM");
    private static final Set<String> ACCESSORY_IDS = Set.of("DWARVEN_METAL");

    private static final Set<String> DRILL_IDS = Set.of(
            "GEMSTONE_GAUNTLET", "TITANIUM_GAUNTLET", "MITHRIL_GAUNTLET",
            "GLOWSTONE_GAUNTLET", "VANQUISHED_GLOWSTONE_GAUNTLET",
            "PICKONIMBUS", "JUNGLE_PICKAXE", "LAPIS_PICKAXE",
            "RUSTY_TITANIUM_PICKAXE", "DIAMOND_PICKAXE");

    private static final String[] MINING_ARMOR_PREFIXES = {
            "TANK_MINER_", "MINER_", "MINERAL_", "GLOSSY_MINERAL_",
            "HARDENED_DIAMOND_", "ARMOR_OF_YOG_", "DIVAN_", "GLACITE_",
            "HEAT_", "FLAME_BREAKER_", "EMBER_", "GOBLIN_", "CRYSTAL_"
    };

    private static final Set<String> FORAGING_TOOL_IDS = Set.of(
            "TREECAPITATOR_AXE", "JUNGLE_AXE", "SWEET_AXE", "ROOKIE_AXE",
            "PROMISING_AXE", "EFFICIENT_AXE", "NEX_TITANUM", "VENATOR_GENESIS");

    private static final String[] FORAGING_ARMOR_PREFIXES = {
            "GROWTH_", "MASTIFF_", "SPEEDSTER_", "YOUNG_DRAGON_", "RABBIT_", "FIG_"
    };
    private static final String[] FORAGING_ARMOR_NAMES = {
            "MASTIFF", "SPEEDSTER", "GROWTH ARMOR"
    };

    private static final Set<String> FISHING_IDS = Set.of(
            "ROD_OF_THE_SEA", "LEGEND_ROD", "MAGMA_ROD", "INFERNO_ROD",
            "HELLFIRE_ROD", "SHINY_ROD", "AUGER_ROD", "YETI_ROD", "FARMER_ROD");

    private static final String[] FISHING_PREFIXES = {
            "SHARK_SCALE_", "DIVER_", "ANGLER_", "SPONGE_", "SALMON_", "SQUID_"
    };
    private static final String[] FISHING_NAMES = {
            "ROD OF THE SEA", "ROD OF LEGENDS", "AUGER ROD", "YETI ROD"
    };

    private LocalCategories() {
    }

    public static String classify(String itemId, boolean hasPetInfo) {
        return classify(itemId, hasPetInfo, "");
    }

    public static String classify(String itemId, boolean hasPetInfo, String itemName) {
        if (itemId == null || itemId.isBlank()) {
            return null;
        }
        String name = normalize(itemName);
        if (hasPetInfo || "PET".equals(itemId) || name.contains("[LVL ")) {
            return PET;
        }
        if (WEAPONS.contains(itemId)) {
            return DUNGEON_WEAPON;
        }
        if (isAccessory(itemId, name)) {
            return ACCESSORY;
        }
        if (isDrill(itemId, name)) {
            return DRILL;
        }
        if (isForagingTool(itemId, name)) {
            return FORAGING_TOOL;
        }
        if (isForagingArmor(itemId, name)) {
            return FORAGING_ARMOR;
        }
        if (isFishing(itemId, name)) {
            return FISHING;
        }
        if (startsWithAny(itemId, MINING_ARMOR_PREFIXES)) {
            return MINING_ARMOR;
        }
        return null;
    }

    private static boolean isAccessory(String itemId, String name) {
        if (ACCESSORY_IDS.contains(itemId) || endsWithAny(itemId, ACCESSORY_SUFFIXES)) {
            return true;
        }
        if (name.contains("MINION SKIN")) {
            return false;
        }
        return containsAny(name, ACCESSORY_NAME_WORDS);
    }

    private static boolean isDrill(String itemId, String name) {
        if (name.contains("DRILL ENGINE") || itemId.endsWith("_DRILL_ENGINE")) {
            return false;
        }
        return DRILL_IDS.contains(itemId) || itemId.contains("DRILL") || itemId.contains("PICKAXE");
    }

    private static boolean isForagingTool(String itemId, String name) {
        return FORAGING_TOOL_IDS.contains(itemId)
                || name.contains("HUNTAXE")
                || name.contains("TREECAPITATOR");
    }

    private static boolean isForagingArmor(String itemId, String name) {
        return startsWithAny(itemId, FORAGING_ARMOR_PREFIXES)
                || containsAny(name, List.of(FORAGING_ARMOR_NAMES));
    }

    private static boolean isFishing(String itemId, String name) {
        return FISHING_IDS.contains(itemId)
                || startsWithAny(itemId, FISHING_PREFIXES)
                || containsAny(name, List.of(FISHING_NAMES));
    }

    private static String normalize(String value) {
        return value == null ? "" : COLOR.matcher(value).replaceAll("").toUpperCase();
    }

    private static boolean startsWithAny(String value, String[] prefixes) {
        for (String prefix : prefixes) {
            if (value.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private static boolean endsWithAny(String value, List<String> suffixes) {
        for (String suffix : suffixes) {
            if (value.endsWith(suffix)) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsAny(String value, List<String> words) {
        for (String word : words) {
            if (value.contains(word)) {
                return true;
            }
        }
        return false;
    }
}
