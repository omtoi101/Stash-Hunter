package com.stashhunter.stashhunter.structures;

/** Biomes of one chunk, sampled in its middle (block x+8, z+8). */
public interface BiomeSampler {
    /** Namespaced biome id at the given height, e.g. minecraft:plains. */
    String biomeAt(int y);

    /** Surface height (MOTION_BLOCKING heightmap) in the middle of the chunk. */
    int surfaceY();
}
