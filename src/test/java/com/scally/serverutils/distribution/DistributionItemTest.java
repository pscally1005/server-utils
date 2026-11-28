package com.scally.serverutils.distribution;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.PotionContents;
import org.bukkit.Material;
import org.bukkit.potion.PotionType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockbukkit.mockbukkit.MockBukkitExtension;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(MockBukkitExtension.class)
class DistributionItemTest {

    @Test
    void pickStack_noNbtHasNoPotionComponent() {
        final DistributionItem item = new DistributionItem(Material.POTION, 0D, 1D, 1, 1, null);
        final org.bukkit.inventory.ItemStack stack = item.pickStack();

        assertFalse(stack.getData(DataComponentTypes.POTION_CONTENTS) != null && stack.getData(DataComponentTypes.POTION_CONTENTS).potion() != null,
                "Expected no potion component when nbtSpec is null");
    }

    @Test
    void pickStack_swiftnessPotion() {
        final DistributionItem item = new DistributionItem(
                Material.POTION, 0D, 1D, 1, 1,
                "[potion_contents={potion:\"swiftness\"}]");
        final org.bukkit.inventory.ItemStack stack = item.pickStack();

        final PotionContents contents = stack.getData(DataComponentTypes.POTION_CONTENTS);
        assertNotNull(contents);
        assertEquals(PotionType.SWIFTNESS, contents.potion());
    }

    @Test
    void pickStack_strongSwiftnessPotion() {
        final DistributionItem item = new DistributionItem(
                Material.POTION, 0D, 1D, 1, 1,
                "[potion_contents={potion:\"strong_swiftness\"}]");
        final org.bukkit.inventory.ItemStack stack = item.pickStack();

        final PotionContents contents = stack.getData(DataComponentTypes.POTION_CONTENTS);
        assertNotNull(contents);
        assertEquals(PotionType.STRONG_SWIFTNESS, contents.potion());
    }

    @Test
    void pickStack_longSwiftnessPotion() {
        final DistributionItem item = new DistributionItem(
                Material.POTION, 0D, 1D, 1, 1,
                "[potion_contents={potion:\"long_swiftness\"}]");
        final org.bukkit.inventory.ItemStack stack = item.pickStack();

        final PotionContents contents = stack.getData(DataComponentTypes.POTION_CONTENTS);
        assertNotNull(contents);
        assertEquals(PotionType.LONG_SWIFTNESS, contents.potion());
    }

    @Test
    void pickStack_splashPotionWithNbt() {
        final DistributionItem item = new DistributionItem(
                Material.SPLASH_POTION, 0D, 1D, 1, 1,
                "[potion_contents={potion:\"swiftness\"}]");
        final org.bukkit.inventory.ItemStack stack = item.pickStack();

        assertEquals(Material.SPLASH_POTION, stack.getType());
        final PotionContents contents = stack.getData(DataComponentTypes.POTION_CONTENTS);
        assertNotNull(contents);
        assertEquals(PotionType.SWIFTNESS, contents.potion());
    }

    @Test
    void pickStack_unknownPotionTypeDoesNotThrow() {
        final DistributionItem item = new DistributionItem(
                Material.POTION, 0D, 1D, 1, 1,
                "[potion_contents={potion:\"nonexistent_potion\"}]");
        assertDoesNotThrow(item::pickStack);
    }

    @Test
    void pickStack_emptyNbtHasNoPotionComponent() {
        final DistributionItem item = new DistributionItem(
                Material.POTION, 0D, 1D, 1, 1, "");
        final org.bukkit.inventory.ItemStack stack = item.pickStack();

        final PotionContents contents = stack.getData(DataComponentTypes.POTION_CONTENTS);
        assertNull(contents);
    }

    @Test
    void pickStack_setsAmount() {
        final DistributionItem item = new DistributionItem(
                Material.AIR, 0D, 1D, 5, 5, null);
        final org.bukkit.inventory.ItemStack stack = item.pickStack();

        assertEquals(5, stack.getAmount());
    }
}
