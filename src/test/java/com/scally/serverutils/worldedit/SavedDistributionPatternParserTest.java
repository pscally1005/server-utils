package com.scally.serverutils.worldedit;

import com.scally.serverutils.distribution.DistributionParser;
import com.scally.serverutils.distribution.SavedDistributionStore;
import com.sk89q.worldedit.WorldEdit;
import com.sk89q.worldedit.extension.factory.BlockFactory;
import com.sk89q.worldedit.extension.factory.PatternFactory;
import com.sk89q.worldedit.extension.input.InputParseException;
import com.sk89q.worldedit.extension.input.ParserContext;
import com.sk89q.worldedit.extension.platform.Actor;
import com.sk89q.worldedit.function.pattern.Pattern;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.world.block.BaseBlock;
import com.sk89q.worldedit.world.block.BlockType;
import org.bukkit.Material;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SavedDistributionPatternParserTest {

    @TempDir
    Path tempDir;

    private SavedDistributionStore store;
    private SavedDistributionPatternParser parser;
    private List<Material> createdBlockPatterns;
    private UUID owner;
    private UUID otherPlayer;

    @BeforeEach
    void setUp() {
        store = new SavedDistributionStore(tempDir.toFile());
        createdBlockPatterns = new ArrayList<>();
        // WorldEdit's block registry is not initialized in unit tests, so fake the
        // material -> block pattern step and record what the parser asked for.
        parser = new SavedDistributionPatternParser(mock(WorldEdit.class), store, material -> {
            createdBlockPatterns.add(material);
            final BlockType blockType = mock(BlockType.class);
            when(blockType.id()).thenReturn("minecraft:" + material.name().toLowerCase());
            final BaseBlock block = mock(BaseBlock.class);
            when(block.getBlockType()).thenReturn(blockType);
            return new Pattern() {
                @Override
                public BaseBlock applyBlock(BlockVector3 position) {
                    return block;
                }
            };
        });
        owner = UUID.randomUUID();
        otherPlayer = UUID.randomUUID();
        store.putIfAbsent(owner, "town_path", "70%dirt_path,15%rooted_dirt,15%coarse_dirt");
    }

    private ParserContext contextFor(UUID uuid) {
        final Actor actor = mock(Actor.class);
        when(actor.isPlayer()).thenReturn(true);
        when(actor.getUniqueId()).thenReturn(uuid);
        final ParserContext context = new ParserContext();
        context.setActor(actor);
        return context;
    }

    private ParserContext consoleContext() {
        final Actor actor = mock(Actor.class);
        when(actor.isPlayer()).thenReturn(false);
        final ParserContext context = new ParserContext();
        context.setActor(actor);
        return context;
    }

    private static Set<String> appliedBlockIds(Pattern pattern, int samples) {
        return IntStream.range(0, samples)
                .mapToObj(i -> pattern.applyBlock(BlockVector3.at(i, 0, 0)).getBlockType().id())
                .collect(Collectors.toSet());
    }

    // --- Non-@ input is left to WorldEdit's built-in parsers ---

    @Test
    void parse_nonAtInput_returnsNull() throws Exception {
        assertNull(parser.parseFromInput("stone", contextFor(owner)));
        assertNull(parser.parseFromInput("70%dirt_path,30%coarse_dirt", contextFor(owner)));
        assertNull(parser.parseFromInput("#clipboard", contextFor(owner)));
        assertNull(parser.parseFromInput("", contextFor(owner)));
        assertNull(parser.parseFromInput(null, contextFor(owner)));
    }

    // --- Happy paths ---

    @Test
    void parse_savedDistribution_returnsPatternOfItsBlocks() throws Exception {
        final Pattern pattern = parser.parseFromInput("@town_path", contextFor(owner));
        assertNotNull(pattern);
        assertEquals(
                Set.of("minecraft:dirt_path", "minecraft:rooted_dirt", "minecraft:coarse_dirt"),
                appliedBlockIds(pattern, 500));
    }

    @Test
    void parse_singleBlockDistribution_alwaysAppliesThatBlock() throws Exception {
        store.putIfAbsent(owner, "just_stone", "stone");
        final Pattern pattern = parser.parseFromInput("@just_stone", contextFor(owner));
        assertEquals(Set.of("minecraft:stone"), appliedBlockIds(pattern, 50));
    }

    @Test
    void parse_equalWeightDistribution_appliesAllBlocks() throws Exception {
        store.putIfAbsent(owner, "mix", "stone,cobblestone");
        final Pattern pattern = parser.parseFromInput("@mix", contextFor(owner));
        assertEquals(Set.of("minecraft:stone", "minecraft:cobblestone"), appliedBlockIds(pattern, 200));
    }

    @Test
    void parse_airDistribution_isAllowed() throws Exception {
        store.putIfAbsent(owner, "mostly_air", "90%air,10%stone");
        final Pattern pattern = parser.parseFromInput("@mostly_air", contextFor(owner));
        assertEquals(Set.of("minecraft:air", "minecraft:stone"), appliedBlockIds(pattern, 500));
    }

    @Test
    void parse_explicitStackOfOne_isAllowed() throws Exception {
        store.putIfAbsent(owner, "one_stone", "stone:1");
        final Pattern pattern = parser.parseFromInput("@one_stone", contextFor(owner));
        assertEquals(Set.of("minecraft:stone"), appliedBlockIds(pattern, 20));
    }

    // --- Player scoping ---

    @Test
    void parse_otherPlayersDistribution_isNotVisible() {
        final InputParseException e = assertThrows(InputParseException.class,
                () -> parser.parseFromInput("@town_path", contextFor(otherPlayer)));
        assertTrue(e.getMessage().contains("no saved distribution named 'town_path'"), e.getMessage());
    }

    @Test
    void parse_sameNameDifferentPlayers_resolvesToOwn() throws Exception {
        store.putIfAbsent(otherPlayer, "town_path", "stone");
        final Pattern pattern = parser.parseFromInput("@town_path", contextFor(otherPlayer));
        assertEquals(Set.of("minecraft:stone"), appliedBlockIds(pattern, 20));
    }

    @Test
    void parse_consoleActor_throwsPlayerScopedError() {
        final InputParseException e = assertThrows(InputParseException.class,
                () -> parser.parseFromInput("@town_path", consoleContext()));
        assertTrue(e.getMessage().contains("player-scoped"), e.getMessage());
    }

    @Test
    void parse_noActor_throwsPlayerScopedError() {
        assertThrows(InputParseException.class,
                () -> parser.parseFromInput("@town_path", new ParserContext()));
        assertThrows(InputParseException.class,
                () -> parser.parseFromInput("@town_path", null));
    }

    // --- Invalid references ---

    @Test
    void parse_unknownName_throwsWithSaveHint() {
        final InputParseException e = assertThrows(InputParseException.class,
                () -> parser.parseFromInput("@nope", contextFor(owner)));
        assertTrue(e.getMessage().contains("no saved distribution named 'nope'"), e.getMessage());
        assertTrue(e.getMessage().contains("/dist save nope"), e.getMessage());
    }

    @Test
    void parse_invalidKey_throws() {
        for (String input : List.of("@", "@bad key", "@bad.key", "@" + "a".repeat(33))) {
            final InputParseException e = assertThrows(InputParseException.class,
                    () -> parser.parseFromInput(input, contextFor(owner)), input);
            assertTrue(e.getMessage().contains("Invalid saved distribution reference"), e.getMessage());
        }
    }

    @Test
    void parse_invalidStoredDistribution_throwsWithReason() {
        store.putIfAbsent(owner, "broken", "not_a_real_material");
        final InputParseException e = assertThrows(InputParseException.class,
                () -> parser.parseFromInput("@broken", contextFor(owner)));
        assertTrue(e.getMessage().contains("Saved distribution 'broken' is invalid"), e.getMessage());
    }

    @Test
    void parse_mixedPercentageStoredDistribution_throws() {
        store.putIfAbsent(owner, "mixed", "50%stone,dirt");
        assertThrows(InputParseException.class,
                () -> parser.parseFromInput("@mixed", contextFor(owner)));
    }

    // --- Entries that cannot be placed as blocks ---

    @Test
    void parse_nonBlockMaterial_throwsNamingItem() {
        store.putIfAbsent(owner, "sticks", "50%stone,50%stick");
        final InputParseException e = assertThrows(InputParseException.class,
                () -> parser.parseFromInput("@sticks", contextFor(owner)));
        assertTrue(e.getMessage().contains("stick"), e.getMessage());
        assertTrue(e.getMessage().contains("not a block"), e.getMessage());
    }

    @Test
    void parse_stackSize_throwsNamingItem() {
        store.putIfAbsent(owner, "stacked", "stone:5");
        final InputParseException e = assertThrows(InputParseException.class,
                () -> parser.parseFromInput("@stacked", contextFor(owner)));
        assertTrue(e.getMessage().contains("stone"), e.getMessage());
        assertTrue(e.getMessage().contains("stack size"), e.getMessage());
    }

    @Test
    void parse_stackSizeRange_throws() {
        store.putIfAbsent(owner, "ranged", "stone:2-5");
        assertThrows(InputParseException.class,
                () -> parser.parseFromInput("@ranged", contextFor(owner)));
    }

    @Test
    void parse_itemNbt_throwsNamingItem() {
        store.putIfAbsent(owner, "potions", "100%potion[potion_contents={potion:\"swiftness\"}]");
        final InputParseException e = assertThrows(InputParseException.class,
                () -> parser.parseFromInput("@potions", contextFor(owner)));
        assertTrue(e.getMessage().contains("NBT"), e.getMessage());
    }

    @Test
    void parse_zeroWeight_throws() {
        store.putIfAbsent(owner, "zero", "0%stone,100%dirt");
        final InputParseException e = assertThrows(InputParseException.class,
                () -> parser.parseFromInput("@zero", contextFor(owner)));
        assertTrue(e.getMessage().contains("non-positive weight"), e.getMessage());
    }

    @Test
    void parse_materialUnknownToWorldEdit_throwsNamingItem() {
        final SavedDistributionPatternParser nullFactoryParser =
                new SavedDistributionPatternParser(mock(WorldEdit.class), store, material -> null);
        final InputParseException e = assertThrows(InputParseException.class,
                () -> nullFactoryParser.parseFromInput("@town_path", contextFor(owner)));
        assertTrue(e.getMessage().contains("dirt_path"), e.getMessage());
        assertTrue(e.getMessage().contains("does not know as a block type"), e.getMessage());
    }

    // --- Weighted-block conversion ---

    @Test
    void toWeightedBlocks_percentages_preserveWeights() throws Exception {
        final List<SavedDistributionPatternParser.WeightedBlock> blocks =
                SavedDistributionPatternParser.toWeightedBlocks(
                        "town_path", DistributionParser.parse("70%dirt_path,15%rooted_dirt,15%coarse_dirt"));
        assertEquals(3, blocks.size());
        assertEquals(Material.DIRT_PATH, blocks.get(0).material());
        assertEquals(70.0, blocks.get(0).weight(), 1e-9);
        assertEquals(Material.ROOTED_DIRT, blocks.get(1).material());
        assertEquals(15.0, blocks.get(1).weight(), 1e-9);
        assertEquals(Material.COARSE_DIRT, blocks.get(2).material());
        assertEquals(15.0, blocks.get(2).weight(), 1e-9);
    }

    @Test
    void toWeightedBlocks_noPercentages_equalWeights() throws Exception {
        final List<SavedDistributionPatternParser.WeightedBlock> blocks =
                SavedDistributionPatternParser.toWeightedBlocks(
                        "mix", DistributionParser.parse("stone,cobblestone,dirt"));
        assertEquals(3, blocks.size());
        for (SavedDistributionPatternParser.WeightedBlock block : blocks) {
            assertEquals(1.0, block.weight(), 1e-9);
        }
    }

    @Test
    void toWeightedBlocks_percentagesNotSummingTo100_keepRelativeWeights() throws Exception {
        final List<SavedDistributionPatternParser.WeightedBlock> blocks =
                SavedDistributionPatternParser.toWeightedBlocks(
                        "odd", DistributionParser.parse("2%stone,1%dirt"));
        assertEquals(2.0, blocks.get(0).weight(), 1e-9);
        assertEquals(1.0, blocks.get(1).weight(), 1e-9);
    }

    @Test
    void toWeightedBlocks_decimalPercentages() throws Exception {
        final List<SavedDistributionPatternParser.WeightedBlock> blocks =
                SavedDistributionPatternParser.toWeightedBlocks(
                        "fine", DistributionParser.parse("12.5%stone,87.5%dirt"));
        assertEquals(12.5, blocks.get(0).weight(), 1e-9);
        assertEquals(87.5, blocks.get(1).weight(), 1e-9);
    }

    // --- Suggestions ---

    @Test
    void suggestions_atPrefix_suggestsOwnKeysFiltered() {
        store.putIfAbsent(owner, "town_wall", "stone");
        store.putIfAbsent(owner, "forest_floor", "dirt");
        store.putIfAbsent(otherPlayer, "town_secret", "stone");

        assertEquals(List.of("@town_path", "@town_wall"),
                parser.getSuggestions("@town", contextFor(owner)).toList());
        assertEquals(List.of("@forest_floor", "@town_path", "@town_wall"),
                parser.getSuggestions("@", contextFor(owner)).toList());
        assertEquals(List.of(), parser.getSuggestions("@zzz", contextFor(owner)).toList());
    }

    @Test
    void suggestions_nonAtInput_empty() {
        assertEquals(List.of(), parser.getSuggestions("sto", contextFor(owner)).toList());
        assertEquals(List.of(), parser.getSuggestions("", contextFor(owner)).toList());
        assertEquals(List.of(), parser.getSuggestions(null, contextFor(owner)).toList());
    }

    @Test
    void suggestions_consoleOrNoActor_empty() {
        assertEquals(List.of(), parser.getSuggestions("@", consoleContext()).toList());
        assertEquals(List.of(), parser.getSuggestions("@", new ParserContext()).toList());
        assertEquals(List.of(), parser.getSuggestions("@", null).toList());
    }

    // --- Integration with WorldEdit's pattern factory ---

    private PatternFactory factoryWithParser() {
        final WorldEdit worldEdit = mock(WorldEdit.class);
        final PatternFactory factory = new PatternFactory(worldEdit);
        when(worldEdit.getPatternFactory()).thenReturn(factory);
        final BlockFactory blockFactory = mock(BlockFactory.class);
        when(worldEdit.getBlockFactory()).thenReturn(blockFactory);
        factory.register(parser);
        return factory;
    }

    @Test
    void factory_atReference_resolvesThroughRegisteredParser() throws Exception {
        final PatternFactory factory = factoryWithParser();
        final Pattern pattern = factory.parseFromInput("@town_path", contextFor(owner));
        assertEquals(
                Set.of("minecraft:dirt_path", "minecraft:rooted_dirt", "minecraft:coarse_dirt"),
                appliedBlockIds(pattern, 500));
    }

    @Test
    void factory_weightedCompositionWithAtReference() throws Exception {
        store.putIfAbsent(owner, "just_stone", "stone");
        final PatternFactory factory = factoryWithParser();
        final Pattern pattern = factory.parseFromInput("50%@town_path,50%@just_stone", contextFor(owner));
        assertEquals(
                Set.of("minecraft:dirt_path", "minecraft:rooted_dirt", "minecraft:coarse_dirt", "minecraft:stone"),
                appliedBlockIds(pattern, 1000));
    }

    @Test
    void factory_nonAtInput_doesNotInvokeSavedDistributionParser() throws Exception {
        final PatternFactory factory = factoryWithParser();
        // No built-in parser matches this either (and WorldEdit's own no-match
        // error cannot even be constructed without an initialized platform),
        // but the point is our parser stays out of the way.
        assertThrows(Exception.class,
                () -> factory.parseFromInput("definitely_not_a_block", contextFor(owner)));
        assertEquals(List.of(), createdBlockPatterns);
    }

    @Test
    void factory_unknownAtReference_throwsOurErrorNotNoMatch() {
        final PatternFactory factory = factoryWithParser();
        final InputParseException e = assertThrows(InputParseException.class,
                () -> factory.parseFromInput("@nope", contextFor(owner)));
        assertTrue(e.getMessage().contains("no saved distribution named 'nope'"), e.getMessage());
    }

    @Test
    void factory_suggestionsIncludeSavedDistributions() {
        final PatternFactory factory = factoryWithParser();
        assertTrue(factory.getSuggestions("@town", contextFor(owner)).contains("@town_path"));
    }
}
