package com.stashhunter.stashhunter.structures;

import net.minecraft.world.level.ChunkPos;

import java.util.Random;
import java.util.function.Function;

/** Start chunks of a random-spread structure set, ported from vanilla 26.3. Chunk positions as {@link ChunkPos#pack}. */
public final class SpreadPlacement {
    /** {@code AbstractSpreadingStructurePlacement.HIGHLY_ARBITRARY_RANDOM_SALT}. */
    private static final int HIGHLY_ARBITRARY_RANDOM_SALT = 10387320;

    private SpreadPlacement() {
    }

    /**
     * Port of {@code RandomSpreadStructurePlacement.getPotentialStructureChunk(long, int, int)} with
     * {@code RandomSpreadType.evaluate}: the one chunk of the spacing×spacing region that may hold a start.
     */
    public static long potentialStart(long seed, RandomSpread p, int chunkX, int chunkZ) {
        int regionX = Math.floorDiv(chunkX, p.spacing());
        int regionZ = Math.floorDiv(chunkZ, p.spacing());
        Random random = WorldgenRandoms.largeFeatureWithSalt(seed, regionX, regionZ, p.salt());
        int range = p.spacing() - p.separation();
        int offsetX = evaluate(p.triangular(), random, range);
        int offsetZ = evaluate(p.triangular(), random, range);
        return ChunkPos.pack(regionX * p.spacing() + offsetX, regionZ * p.spacing() + offsetZ);
    }

    /** Port of {@code RandomSpreadType.evaluate(RandomSource, int)}: LINEAR one draw, TRIANGULAR the mean of two. */
    private static int evaluate(boolean triangular, Random random, int range) {
        return triangular ? (random.nextInt(range) + random.nextInt(range)) / 2 : random.nextInt(range);
    }

    /**
     * Port of {@code AbstractSpreadingStructurePlacement.applyAdditionalChunkRestrictions(int, int, long)} and
     * {@code AbstractSpreadingStructurePlacement.FrequencyReductionMethod}.
     */
    public static boolean passesFrequency(long seed, RandomSpread p, int chunkX, int chunkZ) {
        float frequency = p.frequency();
        if (frequency >= 1.0f) return true;
        return switch (p.reduction()) {
            case DEFAULT -> probabilityReducer(seed, p.salt(), chunkX, chunkZ, frequency);
            case LEGACY_TYPE_1 -> legacyPillagerOutpostReducer(seed, chunkX, chunkZ, frequency);
            case LEGACY_TYPE_2 -> legacyArbitrarySaltProbabilityReducer(seed, chunkX, chunkZ, frequency);
            case LEGACY_TYPE_3 -> legacyProbabilityReducerWithDouble(seed, chunkX, chunkZ, frequency);
        };
    }

    /**
     * Port of {@code AbstractSpreadingStructurePlacement.probabilityReducer(long, int, int, int, float)}. Vanilla
     * passes (salt, x, z) where setLargeFeatureWithSalt expects (x, z, salt); kept as is.
     */
    private static boolean probabilityReducer(long seed, int salt, int chunkX, int chunkZ, float frequency) {
        return WorldgenRandoms.largeFeatureWithSalt(seed, salt, chunkX, chunkZ).nextFloat() < frequency;
    }

    /**
     * Port of {@code AbstractSpreadingStructurePlacement.legacyPillagerOutpostReducer(long, int, int, int, float)};
     * vanilla shifts the chunk coordinates right by 4.
     */
    private static boolean legacyPillagerOutpostReducer(long seed, int chunkX, int chunkZ, float frequency) {
        int x = chunkX >> 4;
        int z = chunkZ >> 4;
        Random random = new Random((long) (x ^ z << 4) ^ seed);
        random.nextInt();
        return random.nextInt((int) (1.0f / frequency)) == 0;
    }

    /** Port of {@code AbstractSpreadingStructurePlacement.legacyArbitrarySaltProbabilityReducer(long, int, int, int, float)}. */
    private static boolean legacyArbitrarySaltProbabilityReducer(long seed, int chunkX, int chunkZ, float frequency) {
        return WorldgenRandoms.largeFeatureWithSalt(seed, chunkX, chunkZ, HIGHLY_ARBITRARY_RANDOM_SALT).nextFloat()
                < frequency;
    }

    /** Port of {@code AbstractSpreadingStructurePlacement.legacyProbabilityReducerWithDouble(long, int, int, int, float)}. */
    private static boolean legacyProbabilityReducerWithDouble(long seed, int chunkX, int chunkZ, float frequency) {
        return WorldgenRandoms.largeFeature(seed, chunkX, chunkZ).nextDouble() < frequency;
    }

    /**
     * Port of {@code AbstractSpreadingStructurePlacement.isStructureChunk(ChunkGeneratorStructureState, int, int)}:
     * {@code RandomSpreadStructurePlacement.isPlacementChunk}, the frequency check and
     * {@code applyInteractionsWithOtherStructures}. Biomes are not checked here.
     *
     * @param otherSets resolves the exclusion zone's set name (e.g. minecraft:villages) to its placement
     */
    public static boolean isStart(long seed, RandomSpread p, int chunkX, int chunkZ,
                                  Function<String, RandomSpread> otherSets) {
        return potentialStart(seed, p, chunkX, chunkZ) == ChunkPos.pack(chunkX, chunkZ)
                && passesFrequency(seed, p, chunkX, chunkZ)
                && !isPlacementForbidden(seed, p, chunkX, chunkZ, otherSets);
    }

    /**
     * Port of {@code AbstractSpreadingStructurePlacement.ExclusionZone.isPlacementForbidden} with
     * {@code ChunkGeneratorStructureState.hasStructureChunkInRange(Holder, int, int, int)}: a start of the other set
     * within chunkCount chunks (square) forbids this one.
     */
    private static boolean isPlacementForbidden(long seed, RandomSpread p, int chunkX, int chunkZ,
                                                Function<String, RandomSpread> otherSets) {
        if (p.exclusionSet() == null) return false;
        RandomSpread other = otherSets.apply(p.exclusionSet());
        int range = p.exclusionChunks();
        for (int x = chunkX - range; x <= chunkX + range; x++) {
            for (int z = chunkZ - range; z <= chunkZ + range; z++) {
                if (isStart(seed, other, x, z, otherSets)) return true;
            }
        }
        return false;
    }
}
