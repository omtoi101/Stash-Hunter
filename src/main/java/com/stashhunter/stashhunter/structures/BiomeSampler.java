package com.stashhunter.stashhunter.structures;

/** Biomes of one chunk, sampled in its middle (block x+8, z+8), and its terrain heights. */
public interface BiomeSampler {
    /** Namespaced biome id at the given height, e.g. minecraft:plains. */
    String biomeAt(int y);

    /** Surface height (MOTION_BLOCKING heightmap) in the middle of the chunk. */
    int surfaceY();

    /**
     * Height of the highest block in the column at absolute block x/z, the client's stand-in for vanilla's
     * WORLD_SURFACE_WG; {@link Integer#MIN_VALUE} when the column lies outside the sampled chunk.
     */
    int heightAt(int blockX, int blockZ);
}
