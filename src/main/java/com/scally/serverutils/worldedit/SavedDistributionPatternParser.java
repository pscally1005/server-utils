package com.scally.serverutils.worldedit;

import com.scally.serverutils.distribution.Distribution;
import com.scally.serverutils.distribution.DistributionItem;
import com.scally.serverutils.distribution.DistributionParser;
import com.scally.serverutils.distribution.InvalidDistributionException;
import com.scally.serverutils.distribution.SavedDistributionStore;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.extension.input.InputParseException;
import com.sk89q.worldedit.extension.input.ParserContext;
import com.sk89q.worldedit.extension.platform.Actor;
import com.sk89q.worldedit.function.pattern.BlockPattern;
import com.sk89q.worldedit.function.pattern.Pattern;
import com.sk89q.worldedit.function.pattern.RandomPattern;
import com.sk89q.worldedit.internal.registry.InputParser;
import com.sk89q.worldedit.world.block.BlockType;
import org.bukkit.Material;
import org.jetbrains.annotations.VisibleForTesting;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * WorldEdit pattern parser that resolves {@code @name} to the invoking player's
 * saved {@code /dist} distribution of that name, e.g.
 * {@code //replace dirt_path @town_path}.
 *
 * <p>Registered with WorldEdit's pattern factory, so it works anywhere a pattern
 * is accepted ({@code //set}, {@code //replace}, brushes, ...), including inside
 * a weighted list such as {@code 50%@town_path,50%stone}. Input that does not
 * start with {@code @} returns {@code null}, leaving it to WorldEdit's built-in
 * parsers.
 *
 * <p>Distributions are player-scoped: {@code @name} only ever resolves against
 * the invoking player's own saved distributions. Entries that cannot be placed
 * as blocks (non-block materials, stack-size specs, item NBT) are rejected with
 * an error rather than silently dropped, since dropping them would change the
 * weights. Blocks are placed with their default state, matching how saved
 * distributions behave elsewhere in the plugin.
 */
public final class SavedDistributionPatternParser extends InputParser<Pattern> {

    public static final String PREFIX = "@";

    private final SavedDistributionStore store;
    private final BlockPatternFactory blockPatternFactory;

    public SavedDistributionPatternParser(WorldEdit worldEdit, SavedDistributionStore store) {
        this(worldEdit, store, SavedDistributionPatternParser::toBlockPattern);
    }

    @VisibleForTesting
    SavedDistributionPatternParser(WorldEdit worldEdit, SavedDistributionStore store,
                                   BlockPatternFactory blockPatternFactory) {
        super(worldEdit);
        this.store = Objects.requireNonNull(store, "store");
        this.blockPatternFactory = Objects.requireNonNull(blockPatternFactory, "blockPatternFactory");
    }

    /**
     * Builds the WorldEdit pattern for one weighted block, or returns null if
     * WorldEdit does not know the material as a block type. A seam for tests,
     * which run without an initialized WorldEdit platform/registry.
     */
    @VisibleForTesting
    @FunctionalInterface
    interface BlockPatternFactory {
        Pattern create(Material material);
    }

    private static Pattern toBlockPattern(Material material) {
        final BlockType blockType = BukkitAdapter.asBlockType(material);
        return blockType == null ? null : new BlockPattern(blockType.getDefaultState());
    }

    /**
     * Registers this parser with WorldEdit's pattern factory, unless one is
     * already registered (e.g. after a plugin reload).
     *
     * @return true if a parser was registered by this call
     */
    public static boolean register(SavedDistributionStore store) {
        final WorldEdit worldEdit = WorldEdit.getInstance();
        final boolean alreadyRegistered = worldEdit.getPatternFactory().getParsers().stream()
                .anyMatch(SavedDistributionPatternParser.class::isInstance);
        if (alreadyRegistered) {
            return false;
        }
        worldEdit.getPatternFactory().register(new SavedDistributionPatternParser(worldEdit, store));
        return true;
    }

    @Override
    public Pattern parseFromInput(String input, ParserContext context) throws InputParseException {
        if (input == null || !input.startsWith(PREFIX)) {
            return null;
        }
        final String name = input.substring(PREFIX.length());
        final String keyError = SavedDistributionStore.validateKey(name);
        if (keyError != null) {
            throw new InputParseException(
                    "Invalid saved distribution reference '" + input + "': " + keyError);
        }

        final Actor actor = context == null ? null : context.getActor();
        if (actor == null || !actor.isPlayer()) {
            throw new InputParseException(
                    "Saved distributions are player-scoped, so '" + input + "' can only be used by a player.");
        }
        final UUID owner = actor.getUniqueId();

        final String raw = store.get(owner, name);
        if (raw == null) {
            throw new InputParseException(
                    "You have no saved distribution named '" + name + "'. Save one with /dist save " + name + " <distribution>.");
        }

        final Distribution distribution;
        try {
            distribution = DistributionParser.parse(raw);
        } catch (InvalidDistributionException e) {
            throw new InputParseException(
                    "Saved distribution '" + name + "' is invalid: " + e.getMessage(), e);
        }

        final RandomPattern pattern = new RandomPattern();
        for (WeightedBlock block : toWeightedBlocks(name, distribution)) {
            final Pattern blockPattern = blockPatternFactory.create(block.material());
            if (blockPattern == null) {
                throw new InputParseException(
                        "Saved distribution '" + name + "' contains " + block.material().name().toLowerCase()
                                + ", which WorldEdit does not know as a block type.");
            }
            pattern.add(blockPattern, block.weight());
        }
        return pattern;
    }

    @Override
    public Stream<String> getSuggestions(String input, ParserContext context) {
        if (input == null || !input.startsWith(PREFIX)) {
            return Stream.empty();
        }
        final Actor actor = context == null ? null : context.getActor();
        if (actor == null || !actor.isPlayer()) {
            return Stream.empty();
        }
        return store.getKeysSorted(actor.getUniqueId()).stream()
                .map(key -> PREFIX + key)
                .filter(suggestion -> suggestion.startsWith(input));
    }

    /**
     * Converts a parsed distribution to weighted blocks, rejecting entries that
     * cannot be placed as blocks.
     */
    @VisibleForTesting
    static List<WeightedBlock> toWeightedBlocks(String name, Distribution distribution)
            throws InputParseException {
        final List<WeightedBlock> blocks = new ArrayList<>();
        for (DistributionItem item : distribution.getMaterials()) {
            final Material material = item.material();
            final String materialName = material.name().toLowerCase();
            if (item.nbtSpec() != null && !item.nbtSpec().isBlank()) {
                throw new InputParseException(
                        "Saved distribution '" + name + "' contains " + materialName
                                + " with item NBT, which cannot be used as a block pattern.");
            }
            if (item.stackSizeMin() != 1 || item.stackSizeMax() != 1) {
                throw new InputParseException(
                        "Saved distribution '" + name + "' contains " + materialName
                                + " with a stack size, which cannot be used as a block pattern.");
            }
            if (!material.isBlock()) {
                throw new InputParseException(
                        "Saved distribution '" + name + "' contains " + materialName
                                + ", which is not a block and cannot be used as a block pattern.");
            }
            final double weight = item.probRangeMax() - item.probRangeMin();
            if (!(weight > 0)) {
                throw new InputParseException(
                        "Saved distribution '" + name + "' contains " + materialName
                                + " with a non-positive weight, which cannot be used as a block pattern.");
            }
            blocks.add(new WeightedBlock(material, weight));
        }
        if (blocks.isEmpty()) {
            throw new InputParseException("Saved distribution '" + name + "' is empty.");
        }
        return blocks;
    }

    @VisibleForTesting
    record WeightedBlock(Material material, double weight) {
    }
}
