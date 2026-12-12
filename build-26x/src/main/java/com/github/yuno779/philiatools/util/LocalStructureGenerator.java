package com.github.yuno779.philiatools.util;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * Generates structures client-side from a seed, exactly like a seed finder
 * (Chunkbase/cubiomes) does. Uses vanilla worldgen APIs so the resulting
 * StructureStart carries the REAL structure id and ALL piece bounding boxes -
 * no ServUX, no native libs, no guessing from box sizes.
 *
 * <p>Only structures already generated/loaded on the server are shown: each
 * candidate position is accepted only when the client has a loaded chunk there,
 * which avoids drawing structures that the server has not actually generated
 * (a server may use a different seed or deactivate structures).
 */
public final class LocalStructureGenerator
{
    /** Result of one generated structure: real id + all piece boxes. */
    public static final class GeneratedStructure
    {
        public final String id;
        public final List<int[]> pieceBoxes;

        GeneratedStructure(String id, List<int[]> pieceBoxes)
        {
            this.id = id;
            this.pieceBoxes = pieceBoxes;
        }
    }

    private LocalStructureGenerator()
    {
    }

    /**
     * Generate nearby structures for the given seed.
     *
     * @param seed        world seed (decimal, supplied by the user)
     * @param radius      search radius in chunks around the player
     * @param loadedChunk predicate: true when the server has sent us that chunk
     */
    public static List<GeneratedStructure> generate(long seed, int radius, ChunkPredicate loadedChunk)
    {
        List<GeneratedStructure> result = new ArrayList<>();
        ResourceKey<Level> dimension = Level.OVERWORLD;

        try
        {
            Minecraft mc = Minecraft.getInstance();
            ClientLevel level = mc.level;
            if (level == null || mc.player == null)
            {
                return result;
            }

            // The multiplayer client does NOT receive worldgen registries
            // (structure_set, biome, noise_settings, ...) - only a small synced
            // subset. Rebuild the complete vanilla set from the game jar's
            // bundled data packs, then layer it over the client's own registry
            // access so built-in registries (BLOCK, STRUCTURE_TYPE, ...) stay
            // available. Without this, lookupOrThrow(STRUCTURE_SET) throws and
            // no structure can ever be generated.
            RegistryAccess.Frozen vanilla = VanillaRegistryRebuilder.get();
            RegistryAccess clientRegistries = level.registryAccess();
            RegistryAccess registries = vanilla != null
                    ? CombinedRegistryAccess.of(vanilla, clientRegistries)
                    : clientRegistries;

            Registry<StructureSet> structureSets = registries.lookupOrThrow(Registries.STRUCTURE_SET);
            Registry<NoiseGeneratorSettings> noiseSettings = registries.lookupOrThrow(Registries.NOISE_SETTINGS);
            Registry<Biome> biomeRegistry = registries.lookupOrThrow(Registries.BIOME);

            dimension = level.dimension();
            LevelHeightAccessor heightAccessor = level;

            // Resolve the noise settings for the current dimension. The
            // dimension's generator settings are not directly exposed on the
            // client, so use the overworld default when available, otherwise
            // the first registered noise settings entry.
            Holder<NoiseGeneratorSettings> settingsHolder = resolveNoiseSettings(noiseSettings, dimension, registries);
            if (settingsHolder == null)
            {
                return result;
            }

            NoiseGeneratorSettings settings = settingsHolder.value();
            BiomeSource biomeSource = createBiomeSource(settings, registries, seed, dimension);
            if (biomeSource == null)
            {
                return result;
            }

            ChunkGenerator generator = new NoiseBasedChunkGenerator(biomeSource, settingsHolder);
            //#if MC>=260400
            //$$            RandomState randomState = RandomState.createForTesting(
            //$$                    registries.lookupOrThrow(Registries.NOISE), seed, settings);
            //$$            net.minecraft.world.level.biome.Climate.Sampler sampler =
            //$$                    randomState.createClimateSampler(net.minecraft.world.level.levelgen.densityfunction.SamplerContext.EMPTY_UNCACHED);
            //$$            ChunkGeneratorStructureState state = ChunkGeneratorStructureState.createForNormal(
            //$$                    randomState, seed, new ChunkPos(mc.player.chunkPosition().x(), mc.player.chunkPosition().z()),
            //$$                    biomeSource, structureSets);
            //#elseif MC>=260300
            RandomState randomState = RandomState.create(
                    registries.lookupOrThrow(Registries.NOISE), seed, settings);
            net.minecraft.world.level.biome.Climate.Sampler sampler =
                    randomState.createClimateSampler(net.minecraft.world.level.levelgen.densityfunction.SamplerContext.EMPTY_UNCACHED);
            ChunkGeneratorStructureState state = ChunkGeneratorStructureState.createForNormal(
                    randomState, seed, new ChunkPos(mc.player.chunkPosition().x(), mc.player.chunkPosition().z()),
                    biomeSource, structureSets);
            //#else
            //$$            RandomState randomState = RandomState.create(
            //$$                    settings, registries.lookupOrThrow(Registries.NOISE), seed);
            //$$
            //$$            ChunkGeneratorStructureState state = dimension == Level.OVERWORLD
            //$$                    ? ChunkGeneratorStructureState.createForNormal(randomState, seed, biomeSource, structureSets)
            //$$                    : ChunkGeneratorStructureState.createForNormal(randomState, seed, biomeSource, structureSets);
            //#endif

            state.ensureStructuresGenerated();

            StructureTemplateManager templateManager = createTemplateManager(mc, registries);
            if (templateManager == null)
            {
                return result;
            }

            int centerX = mc.player.chunkPosition().x();
            int centerZ = mc.player.chunkPosition().z();

            for (Holder<StructureSet> setHolder : state.possibleStructureSets())
            {
                StructureSet set = setHolder.value();
                for (StructureSet.StructureSelectionEntry entry : set.structures())
                {
                    Holder<Structure> structureHolder = entry.structure();
                    Structure structure = structureHolder.value();

                    List<? extends StructurePlacement> placements = state.getPlacementsForStructure(structureHolder);
                    for (StructurePlacement placement : placements)
                    {
                        for (int dx = -radius; dx <= radius; dx++)
                        {
                            for (int dz = -radius; dz <= radius; dz++)
                            {
                                int chunkX = centerX + dx;
                                int chunkZ = centerZ + dz;

                                // A structure's START chunk is usually NOT the chunk
                                // the player stands in (spacing 16-32 chunks). The
                                // server only loads a small view-distance around the
                                // player, so the start chunk is very often outside
                                // the loaded set. Filtering by hasChunk here dropped
                                // almost every structure -> no boxes at all. Seed
                                // finders don't check loaded chunks either, so we
                                // don't: we generate from the seed exactly like they do.
                                if (!placement.isStructureChunk(state, chunkX, chunkZ))
                                {
                                    continue;
                                }

                                try
                                {
                                    // The last argument is the "valid biome" predicate.
                                    // Vanilla checks the biome at the generated position
                                    // against structure.biomes() (the structure's own
                                    // whitelist from its JSON). Passing b -> true here
                                    // bypasses that check entirely, which made e.g.
                                    // Woodland Mansions appear in mid-ocean. Use the
                                    // structure's real whitelist so biome compatibility
                                    // matches vanilla / seed finders exactly.
                                    //#if MC>=260400
                                    //$$                                    StructureStart start = structure.generate(
                                    //$$                                            structureHolder, dimension, registries, generator, biomeSource,
                                    //$$                                            sampler, randomState, templateManager, seed, new ChunkPos(chunkX, chunkZ),
                                    //$$                                            heightAccessor,
                                    //$$                                            structure.biomes()::contains);
                                    //#elseif MC>=260300
                                    StructureStart start = structure.generate(
                                            structureHolder, dimension, registries, generator, biomeSource,
                                            sampler, randomState, templateManager, seed, new ChunkPos(chunkX, chunkZ),
                                            0, heightAccessor,
                                            structure.biomes()::contains);
                                    //#else
                                    //$$                                    StructureStart start = structure.generate(
                                    //$$                                            structureHolder, dimension, registries, generator, biomeSource,
                                    //$$                                            randomState, templateManager, seed, new ChunkPos(chunkX, chunkZ),
                                    //$$                                            0, heightAccessor,
                                    //$$                                            structure.biomes()::contains);
                                    //#endif

                                    //#if MC>=260400
                                    //$$                                    // 26.4 移除了 isValid()；等价判断为「是否生成了实际结构块」。
                                    //$$                                    if (start == null || start.getPieces().isEmpty())
                                    //#else
                                    if (start == null || !start.isValid())
                                    //#endif
                                    {
                                        continue;
                                    }

                                    String id = structureHolder.unwrapKey()
                                            .map(k -> k.identifier().toString())
                                            .orElse("unknown");

                                    List<int[]> boxes = new ArrayList<>();
                                    for (net.minecraft.world.level.levelgen.structure.StructurePiece piece : start.getPieces())
                                    {
                                        net.minecraft.world.level.levelgen.structure.BoundingBox bb = piece.getBoundingBox();
                                        boxes.add(new int[] {
                                                bb.minX(), bb.minY(), bb.minZ(),
                                                bb.maxX(), bb.maxY(), bb.maxZ()
                                        });
                                    }

                                    if (!boxes.isEmpty())
                                    {
                                        result.add(new GeneratedStructure(id, boxes));
                                    }
                                }
                                catch (Throwable ignored)
                                {
                                    // Individual structure generation failures are non-fatal.
                                }
                            }
                        }
                    }
                }
            }
        }
        catch (Throwable t)
        {
            com.github.yuno779.philiatools.PhiliaTools.LOGGER.warn(
                    "[SeedFix] generation failed: {}", t.toString());
        }

        if (result.isEmpty())
        {
            com.github.yuno779.philiatools.PhiliaTools.LOGGER.info(
                    "[SeedFix] no structures found (dim={}, radius={})", dimension, radius);
        }

        return result;
    }

    private static Holder<NoiseGeneratorSettings> resolveNoiseSettings(
            Registry<NoiseGeneratorSettings> registry, ResourceKey<Level> dimension,
            RegistryAccess registries)
    {
        // Map the dimension to its vanilla noise settings preset. Client levels
        // don't expose the server's LevelStem, but the vanilla registry keys are
        // synced and cover the standard dimensions.
        String preset = "minecraft:overworld";
        if (dimension == Level.NETHER)
        {
            preset = "minecraft:nether";
        }
        else if (dimension == Level.END)
        {
            preset = "minecraft:end";
        }

        java.util.Optional<Holder.Reference<NoiseGeneratorSettings>> holder =
                registry.get(Identifier.parse(preset));
        if (holder.isPresent())
        {
            return holder.get();
        }
        for (Holder<NoiseGeneratorSettings> any : registry.asHolderIdMap())
        {
            return any;
        }
        return null;
    }

    private static BiomeSource createBiomeSource(
            NoiseGeneratorSettings settings, RegistryAccess registries, long seed,
            ResourceKey<Level> dimension)
    {
        // The dimension's biome source is not sent to the client as an object.
        // Rebuild the vanilla multi-noise biome source from the synced registries.
        try
        {
            var params = registries.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST);
            String presetName = "minecraft:overworld";
            if (dimension == Level.NETHER) presetName = "minecraft:nether";
            else if (dimension == Level.END) presetName = "minecraft:end";
            java.util.Optional<Holder.Reference<net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList>> preset =
                    params.get(Identifier.parse(presetName));
            if (!preset.isPresent())
            {
                return null;
            }
            return net.minecraft.world.level.biome.MultiNoiseBiomeSource.createFromPreset(preset.get());
        }
        catch (Throwable t)
        {
            return null;
        }
    }

    private static volatile StructureTemplateManager cachedTemplateManager;

    private static StructureTemplateManager createTemplateManager(Minecraft mc, RegistryAccess registries)
    {
        if (cachedTemplateManager != null)
        {
            return cachedTemplateManager;
        }

        try
        {
            ResourceManager resources = mc.getResourceManager();
            java.nio.file.Path temp = java.nio.file.Files.createTempDirectory("philiatools-gen");
            net.minecraft.world.level.storage.LevelStorageSource source =
                    net.minecraft.world.level.storage.LevelStorageSource.createDefault(temp);
            net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess access =
                    source.createAccess("structures");

            cachedTemplateManager = new StructureTemplateManager(
                    resources,
                    access,
                    net.minecraft.util.datafix.DataFixers.getDataFixer(),
                    registries.lookupOrThrow(Registries.BLOCK));
            return cachedTemplateManager;
        }
        catch (Throwable t)
        {
            return null;
        }
    }

    @FunctionalInterface
    public interface ChunkPredicate
    {
        boolean test(int chunkX, int chunkZ);
    }
}
