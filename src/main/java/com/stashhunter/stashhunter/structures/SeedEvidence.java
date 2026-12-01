package com.stashhunter.stashhunter.structures;

import com.stashhunter.stashhunter.signals.SignalCategory;
import com.stashhunter.stashhunter.signals.SignalKind;
import com.stashhunter.stashhunter.utils.StashBlockIndex;
import net.minecraft.core.BlockPos;

import java.util.List;
import java.util.Map;

/**
 * Loot evidence for the placement self-check from the scan indexes: a CONTAINER signal inside the box (inclusive) that
 * is not a dungeon chest, i.e. not within {@value #DUNGEON_RADIUS} blocks of a spawner. Dungeons are common enough
 * to sit next to any phantom start. Spawners themselves count only for fortresses (blaze spawners).
 */
public final class SeedEvidence implements StructureLocator.EvidenceSource {
    // A chunk overlapping the box can have its centre up to half a chunk diagonal (about 12 blocks) outside it.
    private static final int CHUNK_MARGIN = 12;
    /** Dungeon chests stand inside the room, at most about 5.7 blocks from its spawner. */
    static final int DUNGEON_RADIUS = 6;

    private final String dimension;
    private final StashBlockIndex<SignalKind> signals;
    private final StashBlockIndex<Boolean> spawners;

    public SeedEvidence(String dimension, StashBlockIndex<SignalKind> signals, StashBlockIndex<Boolean> spawners) {
        this.dimension = dimension;
        this.signals = signals;
        this.spawners = spawners;
    }

    @Override
    public boolean hasEvidence(StructureKind kind, BlockPos min, BlockPos max) {
        double cx = (min.getX() + max.getX() + 1) / 2.0, cz = (min.getZ() + max.getZ() + 1) / 2.0;
        int radius = (int) Math.ceil(Math.hypot(max.getX() - min.getX() + 1, max.getZ() - min.getZ() + 1) / 2) + CHUNK_MARGIN;
        // Spawners just outside the box still mark a dungeon chest inside it.
        List<BlockPos> nearSpawners = List.copyOf(spawners.near(dimension, cx, cz, radius + DUNGEON_RADIUS).keySet());
        if (kind == StructureKind.FORTRESS) {
            for (BlockPos pos : nearSpawners) {
                if (inside(pos, min, max)) return true;
            }
        }
        for (Map.Entry<BlockPos, SignalKind> e : signals.near(dimension, cx, cz, radius).entrySet()) {
            BlockPos pos = e.getKey();
            if (e.getValue().category() == SignalCategory.CONTAINER && inside(pos, min, max) && !nearSpawner(pos, nearSpawners)) {
                return true;
            }
        }
        return false;
    }

    private static boolean nearSpawner(BlockPos pos, List<BlockPos> spawners) {
        for (BlockPos s : spawners) {
            if (pos.distSqr(s) <= DUNGEON_RADIUS * DUNGEON_RADIUS) return true;
        }
        return false;
    }

    private static boolean inside(BlockPos pos, BlockPos min, BlockPos max) {
        return pos.getX() >= min.getX() && pos.getX() <= max.getX()
            && pos.getY() >= min.getY() && pos.getY() <= max.getY()
            && pos.getZ() >= min.getZ() && pos.getZ() <= max.getZ();
    }
}
