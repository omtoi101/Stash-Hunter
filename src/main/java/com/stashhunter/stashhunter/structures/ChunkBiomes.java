package com.stashhunter.stashhunter.structures;

import net.minecraft.core.QuartPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/** Biomes and surface of a client chunk, read in its middle (block x+8, z+8). */
public final class ChunkBiomes implements BiomeSampler {
    private final LevelChunk chunk;
    private final int quartX;
    private final int quartZ;

    public ChunkBiomes(LevelChunk chunk) {
        this.chunk = chunk;
        this.quartX = QuartPos.fromBlock(chunk.getPos().getMinBlockX() + 8);
        this.quartZ = QuartPos.fromBlock(chunk.getPos().getMinBlockZ() + 8);
    }

    @Override
    public String biomeAt(int y) {
        // The chunk clamps the quart y to its own height range.
        return chunk.getNoiseBiome(quartX, QuartPos.fromBlock(y), quartZ).unwrapKey()
            .map(key -> key.identifier().toString())
            .orElse("");
    }

    @Override
    public int surfaceY() {
        return chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, 8, 8);
    }
}
