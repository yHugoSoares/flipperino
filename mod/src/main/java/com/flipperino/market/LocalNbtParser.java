package com.flipperino.market;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;

/** Decodes Hypixel item_bytes and builds a stable grouping hash without the Python backend. */
public final class LocalNbtParser {
    private static final String VERSION = "local-v1";
    private static final Pattern LEVEL = Pattern.compile("\\[Lvl\\s+(\\d+)\\]");
    private static final Pattern COLOR = Pattern.compile("§.");
    /** Item payloads are normally a few KiB; cap both the encoded text and decoded NBT. */
    private static final int MAX_ENCODED_CHARS = 4 * 1024 * 1024;
    private static final long MAX_DECODED_BYTES = 16L * 1024 * 1024;

    private LocalNbtParser() {
    }

    public static LocalFeatures parse(
            String itemName,
            String tier,
            String itemBytes) {
        if (itemBytes == null || itemBytes.isBlank() || itemBytes.length() > MAX_ENCODED_CHARS) {
            return null;
        }

        CompoundTag extra;
        try {
            byte[] compressed = Base64.getDecoder().decode(itemBytes);
            if (compressed.length > MAX_DECODED_BYTES) {
                return null;
            }
            CompoundTag root = NbtIo.readCompressed(
                    new ByteArrayInputStream(compressed),
                    NbtAccounter.create(MAX_DECODED_BYTES));
            ListTag stacks = root.getListOrEmpty("i");
            if (stacks.size() == 0) {
                return null;
            }
            CompoundTag stack = stacks.getCompoundOrEmpty(0);
            CompoundTag tag = stack.getCompoundOrEmpty("tag");
            extra = tag.getCompoundOrEmpty("ExtraAttributes");
        } catch (Exception exception) {
            return null;
        }

        String itemId = extra.getStringOr("id", "");
        if (itemId.isBlank()) {
            return null;
        }
        boolean pet = extra.contains("petInfo");
        String category = LocalCategories.classify(itemId, pet, itemName);
        if (category == null) {
            return null;
        }

        String resolvedTier = tier == null ? "" : tier.trim().toUpperCase();
        String canonical = canonical(itemId, category, resolvedTier, itemName, extra, pet);
        String featureHash = sha256(canonical);
        String marketKey = pet ? petMarketKey(itemId, itemName, extra) : featureHash;
        if (marketKey == null || marketKey.isBlank()) {
            marketKey = featureHash;
        }
        return new LocalFeatures(itemId, category, resolvedTier, featureHash, marketKey);
    }

    /**
     * Pets are bought as base pets plus optional held items. A held item must not isolate a price
     * cohort, or a 41M Lvl 100 pet with a souvenir looks cheap next to nothing while a 41.96M
     * no-held copy is sitting in the same market.
     */
    private static String petMarketKey(String itemId, String itemName, CompoundTag extra) {
        String rawInfo = extra.getStringOr("petInfo", "");
        try {
            JsonObject info = JsonParser.parseString(rawInfo).getAsJsonObject();
            String type = info.has("type") ? info.get("type").getAsString() : "";
            String tier = info.has("tier") ? info.get("tier").getAsString() : "";
            String level = level(itemName);
            return "PET|" + type + "|" + tier + "|" + level;
        } catch (JsonParseException | IllegalStateException exception) {
            return null;
        }
    }

    private static String canonical(
            String itemId,
            String category,
            String tier,
            String itemName,
            CompoundTag extra,
            boolean pet) {
        StringBuilder builder = new StringBuilder(VERSION)
                .append('|').append(category)
                .append('|').append(itemId)
                .append('|').append(tier);

        if (pet) {
            appendPet(builder, itemName, extra);
        } else {
            builder.append("|reforge=").append(extra.getStringOr("modifier", ""));
            builder.append("|stars=").append(extra.getIntOr("upgrade_level", 0));
            builder.append("|hpb=").append(extra.getIntOr("hot_potato_count", 0));
            builder.append("|recombo=").append(extra.getIntOr("rarity_upgrades", 0) > 0);
            builder.append("|dungeon_level=").append(extra.getIntOr("dungeon_item_level", 0));
            builder.append("|ench=").append(intMap(extra.getCompoundOrEmpty("enchantments")));
            builder.append("|scrolls=").append(stringList(extra.getListOrEmpty("ability_scroll")));
            builder.append("|power_scroll=").append(extra.getStringOr("power_ability_scroll", ""));
            builder.append("|gems=").append(gems(extra.getCompoundOrEmpty("gems")));
            builder.append("|attributes=").append(intMap(extra.getCompoundOrEmpty("attributes")));
            builder.append("|skin=").append(extra.getStringOr("skin", ""));
            builder.append("|dye=").append(extra.getStringOr("dye_item", ""));
            builder.append("|shiny=").append(extra.getIntOr("is_shiny", 0) > 0);
            builder.append("|aow=").append(extra.getIntOr("art_of_war_count", 0));
        }

        return builder.toString();
    }

    private static void appendPet(StringBuilder builder, String itemName, CompoundTag extra) {
        String rawInfo = extra.getStringOr("petInfo", "");
        JsonObject info;
        try {
            info = JsonParser.parseString(rawInfo).getAsJsonObject();
        } catch (JsonParseException | IllegalStateException exception) {
            builder.append("|invalid_pet=").append(rawInfo);
            return;
        }

        String type = info.has("type") ? info.get("type").getAsString() : "";
        String tier = info.has("tier") ? info.get("tier").getAsString() : "";
        String held = info.has("heldItem") && !info.get("heldItem").isJsonNull()
                ? info.get("heldItem").getAsString()
                : "";
        int candy = info.has("candyUsed") ? info.get("candyUsed").getAsInt() : 0;
        String level = level(itemName);

        builder.append("|pet=").append(type)
                .append('|').append(tier)
                .append('|').append(level)
                .append('|').append(held)
                .append('|').append(candy);
    }

    private static String level(String itemName) {
        if (itemName == null) {
            return "";
        }
        Matcher matcher = LEVEL.matcher(COLOR.matcher(itemName).replaceAll(""));
        return matcher.find() ? matcher.group(1) : "";
    }

    private static String intMap(CompoundTag compound) {
        List<String> keys = new ArrayList<>(compound.keySet());
        Collections.sort(keys);
        StringBuilder builder = new StringBuilder();
        for (String key : keys) {
            builder.append(key).append('=').append(compound.getIntOr(key, 0)).append(',');
        }
        return builder.toString();
    }

    private static String stringList(ListTag list) {
        List<String> values = new ArrayList<>();
        for (int index = 0; index < list.size(); index++) {
            values.add(list.getStringOr(index, ""));
        }
        Collections.sort(values);
        return String.join(",", values);
    }

    private static String gems(CompoundTag gems) {
        if (gems.isEmpty()) {
            return "";
        }
        List<String> keys = new ArrayList<>(gems.keySet());
        Collections.sort(keys);
        StringBuilder builder = new StringBuilder();
        for (String key : keys) {
            if (key.equals("unlocked_slots") || key.endsWith("_gem")) {
                continue;
            }
            String quality = gems.getCompoundOrEmpty(key).getStringOr("quality", "");
            if (quality.isEmpty()) {
                quality = gems.getStringOr(key, "");
            }
            builder.append(key).append(':').append(quality).append(',');
        }
        builder.append("unlocked=").append(stringList(gems.getListOrEmpty("unlocked_slots")));
        return builder.toString();
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (int index = 0; index < 16; index++) {
                hex.append(String.format("%02x", digest[index]));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 unavailable", exception);
        }
    }
}
