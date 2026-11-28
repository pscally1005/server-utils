package com.scally.serverutils.distribution;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.PotionContents;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionType;

import java.util.concurrent.ThreadLocalRandom;

public record DistributionItem(Material material, double probRangeMin, double probRangeMax, int stackSizeMin, int stackSizeMax, String nbtSpec) {

    public boolean inRange(double threshold) {
        return threshold > probRangeMin && threshold <= probRangeMax;
    }

    public ItemStack pickStack() {
        final ItemStack itemStack = new ItemStack(material);
        final int amount = ThreadLocalRandom.current().nextInt(stackSizeMin, stackSizeMax + 1);
        itemStack.setAmount(amount);

        if (nbtSpec != null && !nbtSpec.isBlank()) {
            applyNbt(itemStack, nbtSpec);
        }

        return itemStack;
    }

    /**
     * Applies the raw SNBT block (e.g. {@code potion_contents={potion:"swiftness"}})
     * to the given {@link ItemStack} using Paper 1.21's Data Component API.
     * <p>
     * The {@code nbtSpec} is expected to include surrounding brackets, e.g.
     * {@code [potion_contents={potion:"swiftness"}]}.
     *
     * @param stack   the item stack to mutate
     * @param nbtSpec the raw NBT block including brackets
     */
    private static void applyNbt(ItemStack stack, String nbtSpec) {
        final String content = nbtSpec.startsWith("[") && nbtSpec.endsWith("]")
                ? nbtSpec.substring(1, nbtSpec.length() - 1)
                : nbtSpec;

        if (content.startsWith("potion_contents=")) {
            final String potionSnbts = content.substring("potion_contents=".length());
            final String potionTypeName = extractPotionType(potionSnbts);
            if (potionTypeName != null) {
                try {
                    final PotionType potionType = PotionType.valueOf(potionTypeName.toUpperCase());
                    stack.setData(DataComponentTypes.POTION_CONTENTS,
                            PotionContents.potionContents().potion(potionType).build());
                } catch (IllegalArgumentException ignored) {
                    // Unknown potion type; leave the item with no potion component.
                }
            }
        }
    }

    /**
     * Extracts the potion type string from an SNBT fragment like {@code {potion:"swiftness"}}.
     *
     * @return the potion type name (e.g. {@code swiftness}), or {@code null} if not found
     */
    private static String extractPotionType(String potionSnbts) {
        final int potionKey = potionSnbts.indexOf("potion");
        if (potionKey < 0) {
            return null;
        }
        final int quoteStart = potionSnbts.indexOf('"', potionKey);
        if (quoteStart < 0) {
            return null;
        }
        final int quoteEnd = potionSnbts.indexOf('"', quoteStart + 1);
        if (quoteEnd < 0) {
            return null;
        }
        return potionSnbts.substring(quoteStart + 1, quoteEnd);
    }

    @Override
    public String toString() {
        return "DistributionItem{" +
                "material=" + material +
                ", probRangeMin=" + probRangeMin +
                ", probRangeMax=" + probRangeMax +
                ", stackSizeMin=" + stackSizeMin +
                ", stackSizeMax=" + stackSizeMax +
                ", nbtSpec=" + nbtSpec +
                '}';
    }
}
