package com.scally.serverutils.distribution;

import org.bukkit.Material;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class DistributionParser {

    private DistributionParser() {}

    public static Distribution parse(String distributionStr) {
        final String[] materials = distributionStr.split(",");

        final boolean allHavePercentage = doAllMaterialsHavePercentage(materials);
        final boolean noneHavePercentage = doNoMaterialsHavePercentage(materials);

        if (!allHavePercentage && !noneHavePercentage)
            throw new InvalidDistributionException("Materials must either all have percentages, or none!");

        matchAndValidateMaterials(materials);

        if (noneHavePercentage && !anyHasStackSize(materials)) {
            final Set<Material> materialSet = new HashSet<>();
            for (String materialStr : materials) {
                materialSet.add(parseMaterial(materialStr));
            }
            return new Distribution(materialSet);
        }

        final List<DistributionItem> distMaterials = parseRatios(materials, !noneHavePercentage);
        return new Distribution(distMaterials);
    }

    private static boolean doAllMaterialsHavePercentage(String[] materials) {
        return Arrays.stream(materials).allMatch(m -> m.contains("%"));
    }

    private static boolean doNoMaterialsHavePercentage(String[] materials) {
        return Arrays.stream(materials).noneMatch(m -> m.contains("%"));
    }

    private static boolean anyHasStackSize(String[] materials) {
        return Arrays.stream(materials).anyMatch(m -> extractStackSpec(m) != null);
    }

    private static String extractStackSpec(String materialStr) {
        String rest = materialStr;
        final int pct = rest.indexOf('%');
        if (pct >= 0) rest = rest.substring(pct + 1);
        // Only the colon before any NBT block is a stack-size separator.
        final String materialAndStack = splitMaterialAndStack(rest);
        final int colon = materialAndStack.indexOf(':');
        if (colon < 0) return null;
        final String spec = materialAndStack.substring(colon + 1).trim();
        return spec.isEmpty() ? null : spec;
    }

    /**
     * Strips any NBT data block (starting with '[') so that colons inside NBT tags
     * (e.g. {@code potion_contents={potion:"swiftness"}}) are not mistaken for the
     * stack-size separator that appears between a material name and its stack size.
     *
     * @return the material name plus optional stack-size spec, without any NBT block
     */
    private static String splitMaterialAndStack(String rest) {
        final int bracket = rest.indexOf('[');
        return bracket < 0 ? rest : rest.substring(0, bracket);
    }

    /**
     * Extracts the NBT data block (starting with '[') from a distribution material spec,
     * after stripping any leading percentage.
     *
     * @return the NBT block including its brackets, or {@code null} if none is present
     */
    private static String extractNbtSpec(String materialStr) {
        String rest = materialStr;
        final int pct = rest.indexOf('%');
        if (pct >= 0) rest = rest.substring(pct + 1);
        final int bracket = rest.indexOf('[');
        return bracket < 0 ? null : rest.substring(bracket);
    }

    private static void matchAndValidateMaterials(String[] materials) {
        final Set<String> materialIdentities = new HashSet<>();
        for (String materialStr : materials) {
            final Material material = parseMaterial(materialStr);
            if (material == null)
                throw new InvalidDistributionException(String.format("Material %s not found!", materialStr));
            final String nbtSpec = extractNbtSpec(materialStr);
            // The same material with different NBT (e.g. potion[swiftness] vs potion[strong_swiftness])
            // is a different distribution entry; only identical material + NBT is a duplicate.
            final String identity = material.name() + '|' + (nbtSpec == null ? "" : nbtSpec);
            if (materialIdentities.contains(identity))
                throw new InvalidDistributionException(String.format("Material %s was found twice!", materialStr));
            materialIdentities.add(identity);
        }
    }

    private static Material parseMaterial(String materialStr) {
        String rest = materialStr;
        final int pct = rest.indexOf('%');
        if (pct >= 0) rest = rest.substring(pct + 1);
        // Split off any NBT block first so colons inside NBT tags
        // (e.g. potion_contents={potion:"swiftness"}) are not mistaken
        // for the stack-size separator between a material and its stack size.
        final String materialAndStack = splitMaterialAndStack(rest);
        final int colon = materialAndStack.indexOf(':');
        rest = (colon < 0 ? materialAndStack : materialAndStack.substring(0, colon)).trim();
        Material material = Material.matchMaterial(rest);
        if (material == null) {
            try {
                material = Material.valueOf(rest.toUpperCase());
            } catch (IllegalArgumentException ignored) {
            }
        }
        return material;
    }

    private static List<DistributionItem> parseRatios(String[] materials, boolean hasPercentages) {
        final List<DistributionItem> distMaterials = new ArrayList<>();
        double sum = 0D;

        for (String materialStr : materials) {
            double ratio;
            String materialAndStack;
            if (hasPercentages) {
                final String[] parts = materialStr.split("%", 2);
                if (parts.length != 2)
                    throw new InvalidDistributionException(
                            String.format("Found multiple percentage signs: %s", materialStr));
                try {
                    ratio = Double.parseDouble(parts[0]);
                } catch (NumberFormatException exception) {
                    throw new InvalidDistributionException(String.format("Found invalid number: %s", parts[0]));
                }
                materialAndStack = parts[1];
            } else {
                ratio = 1D;
                materialAndStack = materialStr;
            }

            final Material material = parseMaterial(materialAndStack);
            if (material == null)
                throw new InvalidDistributionException(String.format("Material %s not found!", materialStr));

            final int[] stack = parseStackSize(extractStackSpec(materialAndStack), materialStr);
            final String nbtSpec = extractNbtSpec(materialAndStack);

            sum += ratio;
            distMaterials.add(new DistributionItem(material, sum - ratio, sum, stack[0], stack[1], nbtSpec));
        }
        return distMaterials;
    }

    private static int[] parseStackSize(String stackSpec, String original) {
        if (stackSpec == null || stackSpec.isEmpty()) {
            return new int[]{1, 1};
        }
        if (stackSpec.contains("-")) {
            final String[] range = stackSpec.split("-", 2);
            int min, max;
            try {
                min = Integer.parseInt(range[0].trim());
                max = Integer.parseInt(range[1].trim());
            } catch (NumberFormatException exception) {
                throw new InvalidDistributionException(String.format("Found invalid stack size: %s", stackSpec));
            }
            if (min < 1 || max < 1 || min > max) {
                throw new InvalidDistributionException(String.format("Invalid stack size range: %s", stackSpec));
            }
            if (max > 64) {
                throw new InvalidDistributionException(String.format("Stack size exceeds 64: %s", stackSpec));
            }
            return new int[]{min, max};
        }
        int amount;
        try {
            amount = Integer.parseInt(stackSpec.trim());
        } catch (NumberFormatException exception) {
            throw new InvalidDistributionException(String.format("Found invalid stack size: %s", stackSpec));
        }
        if (amount < 1 || amount > 64) {
            throw new InvalidDistributionException(String.format("Invalid stack size: %s", stackSpec));
        }
        return new int[]{amount, amount};
    }
}
