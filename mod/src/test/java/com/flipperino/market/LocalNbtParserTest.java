package com.flipperino.market;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class LocalNbtParserTest {
    private static final Path FIXTURES = Path.of("..", "backend", "tests", "fixtures", "nbt");

    private static String encoded(String name) throws IOException {
        return Files.readString(FIXTURES.resolve(name + ".b64")).trim();
    }

    @Test
    void parsesHyperionAndClassifiesIt() throws IOException {
        LocalFeatures features = LocalNbtParser.parse(
                "Heroic Hyperion",
                "MYTHIC",
                encoded("weapon"));

        assertNotNull(features);
        assertEquals("HYPERION", features.itemId());
        assertEquals(LocalCategories.DUNGEON_WEAPON, features.category());
        assertEquals(32, features.featureHash().length());
        assertEquals(features.featureHash(), features.marketKey());
    }

    @Test
    void parsesPetWithLevelAndHeldItemIntoStableHash() throws IOException {
        String item = encoded("pet");
        LocalFeatures first = LocalNbtParser.parse("[Lvl 94] Mosquito", "RARE", item);
        LocalFeatures second = LocalNbtParser.parse("[Lvl 94] Mosquito", "RARE", item);

        assertNotNull(first);
        assertEquals("PET", first.itemId());
        assertEquals(LocalCategories.PET, first.category());
        assertEquals(first.featureHash(), second.featureHash());
        assertEquals("PET|MOSQUITO|RARE|94", first.marketKey());
    }

    @Test
    void parsesDungeonArmor() throws IOException {
        LocalFeatures features = LocalNbtParser.parse(
                "Ancient Maxor's Boots",
                "MYTHIC",
                encoded("armor"));

        assertNotNull(features);
        assertEquals("SPEED_WITHER_BOOTS", features.itemId());
        assertEquals(LocalCategories.DUNGEON_ARMOR, features.category());
    }

    @Test
    void tierIsPartOfTheGroupingHash() throws IOException {
        String item = encoded("armor");
        LocalFeatures mythic = LocalNbtParser.parse("Ancient Maxor's Boots", "MYTHIC", item);
        LocalFeatures legendary = LocalNbtParser.parse("Ancient Maxor's Boots", "LEGENDARY", item);

        assertNotEquals(mythic.featureHash(), legendary.featureHash());
    }

    @Test
    void malformedDataIsIgnored() {
        assertNull(LocalNbtParser.parse("Broken", "RARE", "not-base64"));
        assertNull(LocalNbtParser.parse("Broken", "RARE", null));
        assertNull(LocalNbtParser.parse("Broken", "RARE", ""));
    }

    @Test
    void oversizedPayloadsAreRejectedBeforeDecoding() {
        String oversized = "A".repeat(4 * 1024 * 1024 + 1);

        assertNull(LocalNbtParser.parse("Broken", "RARE", oversized));
    }
}
