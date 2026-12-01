package com.stashhunter.stashhunter.structures;

/** A confirmed structure start that contains a position; startChunk as ChunkPos.pack. */
public record StructureHit(StructureKind kind, long startChunk) {
}
