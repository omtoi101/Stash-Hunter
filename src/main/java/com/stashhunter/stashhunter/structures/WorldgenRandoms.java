package com.stashhunter.stashhunter.structures;

import java.util.Random;

/**
 * Seeded randoms as vanilla's {@code WorldgenRandom} over a {@code LegacyRandomSource}. {@link Random} is the same
 * 48-bit LCG (same seed scrambling, {@code next(bits)}, {@code nextInt}, {@code nextLong}, {@code nextFloat},
 * {@code nextDouble}), so it reproduces the vanilla sequence.
 */
public final class WorldgenRandoms {
    private WorldgenRandoms() {
    }

    /** Port of {@code WorldgenRandom.setLargeFeatureWithSalt(long seed, int x, int z, int salt)}. */
    public static Random largeFeatureWithSalt(long seed, int x, int z, int salt) {
        return new Random(x * 341873128712L + z * 132897987541L + seed + salt);
    }

    /** Port of {@code WorldgenRandom.setLargeFeatureSeed(long seed, int x, int z)}. */
    public static Random largeFeature(long seed, int x, int z) {
        Random random = new Random(seed);
        long a = random.nextLong();
        long b = random.nextLong();
        random.setSeed(x * a ^ z * b ^ seed);
        return random;
    }
}
