package com.stashhunter.stashhunter.structures;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.MapCodec;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Vec3i;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.placement.AbstractSpreadingStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.AbstractSpreadingStructurePlacement.FrequencyReductionMethod;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Compares the placement port with the vanilla 26.3 classes for all 16 structure sets, 3 seeds and a fixed chunk grid
 * including negative coordinates.
 *
 * <p>Exception to the "no Minecraft bootstrap in unit tests" rule (controller ruling of the final review): this one
 * class bootstraps Minecraft ({@code SharedConstants.tryDetectVersion} + {@code Bootstrap.bootStrap}) because only
 * the real classes can prove the port. The vanilla placements are built from the parsed set data (the codecs need
 * registries); {@code WorldgenDataTest} covers the parsing. The ring positions come from the private
 * {@code ChunkGeneratorStructureState.generateRingPositions} with a biome source whose biome search finds nothing, so
 * they are the positions before the biome shift, exactly what {@link RingPlacement} computes.
 */
class VanillaPlacementDifferentialTest {
    private static final long[] SEEDS = {20261128L, -4172144997902289642L, 1L};
    private static final int GRID_MIN = -400;
    private static final int GRID_MAX = 400;
    private static final int GRID_STEP = 13;

    private static WorldgenData data;
    private static final Map<String, Holder<net.minecraft.world.level.levelgen.structure.StructureSet>> VANILLA_SETS =
        new HashMap<>();

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        data = WorldgenData.loadFromJar().orElseThrow();
        // Exclusion targets first, so a set's exclusion zone can point at the other set's vanilla holder.
        for (int pass = 0; pass < 2; pass++) {
            for (StructureSet set : data.sets()) {
                if (!(set.placement() instanceof RandomSpread p) || VANILLA_SETS.containsKey(set.name())) continue;
                if (p.exclusionSet() != null && !VANILLA_SETS.containsKey(p.exclusionSet())) continue;
                VANILLA_SETS.put(set.name(), Holder.direct(
                    new net.minecraft.world.level.levelgen.structure.StructureSet(List.of(), vanilla(p))));
            }
        }
    }

    @SuppressWarnings("deprecation") // ExclusionZone is deprecated in 26.3 but still what the set data uses
    private static RandomSpreadStructurePlacement vanilla(RandomSpread p) {
        Optional<AbstractSpreadingStructurePlacement.ExclusionZone> exclusion = p.exclusionSet() == null
            ? Optional.empty()
            : Optional.of(new AbstractSpreadingStructurePlacement.ExclusionZone(VANILLA_SETS.get(p.exclusionSet()),
                p.exclusionChunks()));
        return new RandomSpreadStructurePlacement(Vec3i.ZERO, FrequencyReductionMethod.valueOf(p.reduction().name()),
            p.frequency(), p.salt(), exclusion, p.spacing(), p.separation(),
            p.triangular() ? RandomSpreadType.TRIANGULAR : RandomSpreadType.LINEAR);
    }

    private static ChunkGeneratorStructureState state(long seed) throws ReflectiveOperationException {
        Constructor<ChunkGeneratorStructureState> ctor = ChunkGeneratorStructureState.class.getDeclaredConstructor(
            RandomState.class, BiomeSource.class, long.class, ChunkPos.class, long.class, List.class);
        ctor.setAccessible(true);
        return ctor.newInstance(null, new NoBiomeSource(), seed, new ChunkPos(0, 0), seed, List.of());
    }

    @Test
    void allSixteenSetsAreCovered() {
        assertEquals(16, data.sets().size());
        assertEquals(15, VANILLA_SETS.size(), "every random-spread set has a vanilla placement");
    }

    @Test
    void potentialStartAndFrequencyMatchVanilla() {
        int checks = 0;
        for (long seed : SEEDS) {
            for (StructureSet set : data.sets()) {
                if (!(set.placement() instanceof RandomSpread p)) continue;
                RandomSpreadStructurePlacement v = (RandomSpreadStructurePlacement) VANILLA_SETS.get(set.name()).value().placement();
                for (int x = GRID_MIN; x <= GRID_MAX; x += GRID_STEP) {
                    for (int z = GRID_MIN; z <= GRID_MAX; z += GRID_STEP) {
                        ChunkPos vp = v.getPotentialStructureChunk(seed, x, z);
                        assertEquals(ChunkPos.pack(vp.x(), vp.z()), SpreadPlacement.potentialStart(seed, p, x, z),
                            set.name() + " potential " + x + "," + z + " seed " + seed);
                        assertEquals(v.applyAdditionalChunkRestrictions(x, z, seed),
                            SpreadPlacement.passesFrequency(seed, p, x, z),
                            set.name() + " frequency " + x + "," + z + " seed " + seed);
                        checks++;
                    }
                }
            }
        }
        assertTrue(checks > 100_000, "checks: " + checks);
    }

    @Test
    void everyFrequencyReducerMatchesVanilla() {
        // Most sets have frequency 1 and skip the reducer: exercise all four with real salts and lower frequencies.
        int generated = 0, checks = 0;
        for (long seed : SEEDS) {
            for (FrequencyReduction reduction : FrequencyReduction.values()) {
                FrequencyReductionMethod method = FrequencyReductionMethod.valueOf(reduction.name());
                for (float frequency : new float[] {0.2f, 0.5f, 0.8f}) {
                    for (int salt : new int[] {10387312, 165745296, 14357621}) {
                        RandomSpread p = new RandomSpread(32, 8, salt, false, frequency, reduction, null, 0);
                        for (int x = GRID_MIN; x <= GRID_MAX; x += 37) {
                            for (int z = GRID_MIN; z <= GRID_MAX; z += 37) {
                                boolean vanilla = method.shouldGenerate(seed, salt, x, z, frequency);
                                assertEquals(vanilla, SpreadPlacement.passesFrequency(seed, p, x, z),
                                    reduction + " f" + frequency + " salt " + salt + " at " + x + "," + z);
                                if (vanilla) generated++;
                                checks++;
                            }
                        }
                    }
                }
            }
        }
        assertTrue(generated > checks / 10 && generated < checks * 9 / 10, generated + " of " + checks);
    }

    @Test
    void isStartMatchesVanillaIncludingExclusionZones() throws ReflectiveOperationException {
        int starts = 0;
        for (long seed : SEEDS) {
            ChunkGeneratorStructureState state = state(seed);
            StructureLocator locator = new StructureLocator(seed, data);
            for (StructureSet set : data.sets()) {
                if (!(set.placement() instanceof RandomSpread p)) continue;
                RandomSpreadStructurePlacement v = (RandomSpreadStructurePlacement) VANILLA_SETS.get(set.name()).value().placement();
                int regions = Math.max(3, 160 / p.spacing());
                for (int rx = -regions; rx < regions; rx++) {
                    for (int rz = -regions; rz < regions; rz++) {
                        long potential = SpreadPlacement.potentialStart(seed, p, rx * p.spacing(), rz * p.spacing());
                        int x = ChunkPos.getX(potential), z = ChunkPos.getZ(potential);
                        boolean vanilla = v.isStructureChunk(state, x, z);
                        assertEquals(vanilla, SpreadPlacement.isStart(seed, p, x, z, name -> spread(name)),
                            set.name() + " isStart " + x + "," + z + " seed " + seed);
                        assertEquals(vanilla, locator.isStart(set.name(), x, z),
                            set.name() + " locator " + x + "," + z + " seed " + seed);
                        // A chunk next to the potential one is never a start.
                        assertEquals(v.isStructureChunk(state, x + 1, z), SpreadPlacement.isStart(seed, p, x + 1, z,
                            name -> spread(name)), set.name() + " neighbour " + (x + 1) + "," + z);
                        if (vanilla) starts++;
                    }
                }
            }
        }
        assertTrue(starts > 1000, "starts: " + starts);
    }

    private static RandomSpread spread(String name) {
        return assertInstanceOf(RandomSpread.class, data.set(name).placement());
    }

    @Test
    void ringPositionsMatchVanilla() throws ReflectiveOperationException {
        ConcentricRings rings = assertInstanceOf(ConcentricRings.class, data.set("minecraft:strongholds").placement());
        ConcentricRingsStructurePlacement v = new ConcentricRingsStructurePlacement(rings.distance(), rings.spread(),
            rings.count(), HolderSet.empty());
        Method generate = ChunkGeneratorStructureState.class.getDeclaredMethod("generateRingPositions", Holder.class,
            ConcentricRingsStructurePlacement.class);
        generate.setAccessible(true);
        for (long seed : SEEDS) {
            Holder<net.minecraft.world.level.levelgen.structure.StructureSet> holder = Holder.direct(
                new net.minecraft.world.level.levelgen.structure.StructureSet(List.of(), v));
            @SuppressWarnings("unchecked")
            List<ChunkPos> vanilla = ((CompletableFuture<List<ChunkPos>>) generate.invoke(state(seed), holder, v)).join();
            List<Long> expected = new ArrayList<>();
            for (ChunkPos pos : vanilla) expected.add(ChunkPos.pack(pos.x(), pos.z()));
            assertEquals(expected, RingPlacement.positions(seed, rings), "seed " + seed);
        }
    }

    @Test
    void startRotationMatchesVanilla() {
        for (long seed : SEEDS) {
            for (int x = GRID_MIN; x <= GRID_MAX; x += GRID_STEP) {
                for (int z = GRID_MIN; z <= GRID_MAX; z += GRID_STEP) {
                    WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0L));
                    random.setLargeFeatureSeed(seed, x, z);
                    assertEquals(Rotation.getRandom(random).ordinal(), StructurePick.startRotation(seed, x, z),
                        "rotation " + x + "," + z + " seed " + seed);
                }
            }
        }
    }

    /** A biome source whose horizontal biome search never finds anything, so ring positions stay unshifted. */
    private static final class NoBiomeSource extends BiomeSource {
        @Override
        protected MapCodec<? extends BiomeSource> codec() {
            throw new UnsupportedOperationException();
        }

        @Override
        protected Stream<Holder<Biome>> collectPossibleBiomes() {
            return Stream.empty();
        }

        @Override
        public BiomeResolver createResolver(Climate.Sampler sampler) {
            throw new UnsupportedOperationException();
        }

        @Override
        public com.mojang.datafixers.util.Pair<BlockPos, Holder<Biome>> findBiomeHorizontal(int x, int y, int z,
                int radius, Predicate<Holder<Biome>> allowed, RandomSource random, RandomState randomState) {
            return null;
        }
    }
}
