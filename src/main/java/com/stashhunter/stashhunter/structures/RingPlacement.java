package com.stashhunter.stashhunter.structures;

import net.minecraft.world.level.ChunkPos;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Concentric-ring positions (strongholds), ported from vanilla 26.3. */
public final class RingPlacement {
    private RingPlacement() {
    }

    /**
     * Port of {@code ChunkGeneratorStructureState.generateRingPositions(Holder, ConcentricRingsStructurePlacement)}
     * for a normal world (concentricRingsSeed = level seed). Vanilla then moves each position to a preferred biome
     * within 112 blocks ({@code BiomeSource.findBiomeHorizontal}); that search is left out, so these are the ring
     * positions before it. Each vanilla {@code fork()} consumes one {@code nextLong()} of the ring random, which is
     * kept so that later positions stay exact. Chunk positions as {@link ChunkPos#pack}.
     */
    public static List<Long> positions(long seed, ConcentricRings p) {
        int distance = p.distance();
        int count = p.count();
        List<Long> result = new ArrayList<>(count);
        if (count == 0) return result;
        int spread = p.spread();
        Random random = new Random(seed);
        double angle = random.nextDouble() * Math.PI * 2.0;
        int positionInRing = 0;
        int ring = 0;
        for (int i = 0; i < count; i++) {
            double dist = (double) (4 * distance + distance * ring * 6) + (random.nextDouble() - 0.5) * (distance * 2.5);
            int x = (int) Math.round(Math.cos(angle) * dist);
            int z = (int) Math.round(Math.sin(angle) * dist);
            random.nextLong(); // fork() for the biome search
            result.add(ChunkPos.pack(x, z));
            angle += Math.PI * 2 / spread;
            if (++positionInRing == spread) {
                ring++;
                positionInRing = 0;
                spread += 2 * spread / (ring + 1);
                spread = Math.min(spread, count - i);
                angle += random.nextDouble() * Math.PI * 2.0;
            }
        }
        return result;
    }
}
