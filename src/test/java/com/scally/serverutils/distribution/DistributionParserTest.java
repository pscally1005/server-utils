package com.scally.serverutils.distribution;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DistributionParserTest {

    @Test
    void parse_oneMaterial() {
        final String str = "birch_stairs";
        final Distribution distribution = DistributionParser.parse(str);
        assertNotNull(distribution);

        final List<DistributionItem> pairs = distribution.getMaterials();
        assertEquals(1, pairs.size());
        assertEquals(Material.BIRCH_STAIRS, pairs.getFirst().material());
        assertEquals(1D, pairs.getFirst().probRangeMax());
    }

    @Test
    void parse_oneMaterialWithRatio() {
        final String str = "33%oak_log";
        final Distribution distribution = DistributionParser.parse(str);
        assertNotNull(distribution);

        final List<DistributionItem> pairs = distribution.getMaterials();
        assertEquals(1, pairs.size());
        assertEquals(Material.OAK_LOG, pairs.getFirst().material());
        assertEquals(33D, pairs.getFirst().probRangeMax());
    }

    @Test
    void parse_twoMaterials() {
        final String str = "50%cobblestone,50%oak_planks";
        final Distribution distribution = DistributionParser.parse(str);
        assertNotNull(distribution);

        final List<DistributionItem> pairs = distribution.getMaterials();
        assertEquals(2, pairs.size());

        assertEquals(Material.COBBLESTONE, pairs.get(0).material());
        assertEquals(50D, pairs.get(0).probRangeMax());

        assertEquals(Material.OAK_PLANKS, pairs.get(1).material());
        assertEquals(100D, pairs.get(1).probRangeMax());
    }

    @Test
    void parse_threeMaterialsNoRatio() {
        final String str = "birch_planks,oak_planks,spruce_planks";
        final Distribution distribution = DistributionParser.parse(str);
        assertNotNull(distribution);

        final List<DistributionItem> pairs = distribution.getMaterials();
        assertEquals(3, pairs.size());

        boolean hasBirch = false;
        boolean hasOak = false;
        boolean hasSpruce = false;

        for (int i = 0; i < pairs.size(); i++) {
            assertEquals(i + 1D, pairs.get(i).probRangeMax());
            switch (pairs.get(i).material()) {
                case BIRCH_PLANKS -> hasBirch = true;
                case OAK_PLANKS -> hasOak = true;
                case SPRUCE_PLANKS -> hasSpruce = true;
            }
        }

        assertTrue(hasBirch);
        assertTrue(hasOak);
        assertTrue(hasSpruce);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "50%cobblestone,50%pine_log",       // invalid material
            "25%cobbled_deepslate,deepslate",   // mix percentages + non-percentages
            "25%oak_planks,35%%oak_slabs",      // multiple percent signs in material
            "sponge,sponge"                     // material found twice
    })
    void parse_invalidInput(String arg) {
        assertThrows(InvalidDistributionException.class, () -> DistributionParser.parse(arg));
    }
    @Test
    void parse_stackSizeFixed() {
        final Distribution distribution = DistributionParser.parse("50%sugar:25,50%air");
        final List<DistributionItem> pairs = distribution.getMaterials();
        assertEquals(25, pairs.get(0).stackSizeMin());
        assertEquals(25, pairs.get(0).stackSizeMax());
        assertEquals(1, pairs.get(1).stackSizeMin());
        assertEquals(1, pairs.get(1).stackSizeMax());
    }

    @Test
    void parse_stackSizeRange() {
        final Distribution distribution = DistributionParser.parse("sugar:10-30,air");
        final List<DistributionItem> pairs = distribution.getMaterials();
        assertEquals(10, pairs.get(0).stackSizeMin());
        assertEquals(30, pairs.get(0).stackSizeMax());
        assertEquals(1, pairs.get(1).stackSizeMin());
        assertEquals(1, pairs.get(1).stackSizeMax());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "sugar:0",
            "sugar:30-10",
            "sugar:65"
    })
    void parse_invalidStackSize(String arg) {
        assertThrows(InvalidDistributionException.class, () -> DistributionParser.parse(arg));
    }

    @Test
    void parse_multiMaterialWithStacks() {
        final Distribution distribution = DistributionParser.parse("50%sugar:10-24,50%dirt:9,10%stone");
        final List<DistributionItem> pairs = distribution.getMaterials();
        assertEquals(3, pairs.size());
    }

    @Test
    void parse_singleMaterialWithNbt() {
        final String str = "potion[potion_contents={potion:\"swiftness\"}]";
        final Distribution distribution = DistributionParser.parse(str);
        assertNotNull(distribution);

        final List<DistributionItem> pairs = distribution.getMaterials();
        assertEquals(1, pairs.size());
        assertEquals(Material.POTION, pairs.getFirst().material());
        assertEquals(1D, pairs.getFirst().probRangeMax());
        assertEquals(1, pairs.getFirst().stackSizeMin());
        assertEquals(1, pairs.getFirst().stackSizeMax());
    }

    @Test
    void parse_fillContainerPotionMixWithNbt() {
        final String str = "40%air,30%potion[potion_contents={potion:\"swiftness\"}],10%potion[potion_contents={potion:\"strong_swiftness\"}],10%potion[potion_contents={potion:\"long_swiftness\"}],10%splash_potion[potion_contents={potion:\"swiftness\"}]";
        final Distribution distribution = DistributionParser.parse(str);
        assertNotNull(distribution);

        final List<DistributionItem> pairs = distribution.getMaterials();
        assertEquals(5, pairs.size());

        assertEquals(Material.AIR, pairs.get(0).material());
        assertEquals(40D, pairs.get(0).probRangeMax());

        assertEquals(Material.POTION, pairs.get(1).material());
        assertEquals(70D, pairs.get(1).probRangeMax());

        assertEquals(Material.POTION, pairs.get(2).material());
        assertEquals(80D, pairs.get(2).probRangeMax());

        assertEquals(Material.POTION, pairs.get(3).material());
        assertEquals(90D, pairs.get(3).probRangeMax());

        assertEquals(Material.SPLASH_POTION, pairs.get(4).material());
        assertEquals(100D, pairs.get(4).probRangeMax());
    }

    @Test
    void parse_stackSizeWithNbt() {
        final Distribution distribution = DistributionParser.parse("50%potion:25[potion_contents={potion:\"swiftness\"}],50%air");
        final List<DistributionItem> pairs = distribution.getMaterials();
        assertEquals(2, pairs.size());

        assertEquals(Material.POTION, pairs.get(0).material());
        assertEquals(50D, pairs.get(0).probRangeMax());
        assertEquals(25, pairs.get(0).stackSizeMin());
        assertEquals(25, pairs.get(0).stackSizeMax());

        assertEquals(Material.AIR, pairs.get(1).material());
        assertEquals(100D, pairs.get(1).probRangeMax());
        assertEquals(1, pairs.get(1).stackSizeMin());
        assertEquals(1, pairs.get(1).stackSizeMax());
    }

    @Test
    void parse_sameMaterialDifferentNbtAllowed() {
        final String str = "50%potion[potion_contents={potion:\"swiftness\"}],50%potion[potion_contents={potion:\"strong_swiftness\"}]";
        final Distribution distribution = DistributionParser.parse(str);
        assertNotNull(distribution);
        assertEquals(2, distribution.getMaterials().size());
    }

    @Test
    void parse_sameMaterialSameNbtStillInvalid() {
        final String str = "50%potion[potion_contents={potion:\"swiftness\"}],50%potion[potion_contents={potion:\"swiftness\"}]";
        assertThrows(InvalidDistributionException.class, () -> DistributionParser.parse(str));
    }
}
