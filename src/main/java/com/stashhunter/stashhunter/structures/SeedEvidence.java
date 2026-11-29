package com.stashhunter.stashhunter.structures;

import com.stashhunter.stashhunter.signals.EntitySignalIndex;
import com.stashhunter.stashhunter.signals.Signal;
import com.stashhunter.stashhunter.signals.SignalCategory;
import com.stashhunter.stashhunter.signals.SignalKind;
import com.stashhunter.stashhunter.utils.StashBlockIndex;
import net.minecraft.core.BlockPos;

import java.util.Map;

/**
 * Loot evidence for the placement self-check from the scan indexes: a CONTAINER signal, a spawner or a chest
 * minecart inside the box (inclusive).
 */
public final class SeedEvidence implements StructureLocator.EvidenceSource {
    // A chunk overlapping the box can have its centre up to half a chunk diagonal (about 12 blocks) outside it.
    private static final int CHUNK_MARGIN = 12;

    private final String dimension;
    private final StashBlockIndex<SignalKind> signals;
    private final EntitySignalIndex entities;
    private final StashBlockIndex<Boolean> spawners;

    public SeedEvidence(String dimension, StashBlockIndex<SignalKind> signals, EntitySignalIndex entities,
                        StashBlockIndex<Boolean> spawners) {
        this.dimension = dimension;
        this.signals = signals;
        this.entities = entities;
        this.spawners = spawners;
    }

    @Override
    public boolean hasEvidence(StructureKind kind, BlockPos min, BlockPos max) {
        double cx = (min.getX() + max.getX() + 1) / 2.0, cz = (min.getZ() + max.getZ() + 1) / 2.0;
        int radius = (int) Math.ceil(Math.hypot(max.getX() - min.getX() + 1, max.getZ() - min.getZ() + 1) / 2) + CHUNK_MARGIN;
        for (Map.Entry<BlockPos, SignalKind> e : signals.near(dimension, cx, cz, radius).entrySet()) {
            if (e.getValue().category() == SignalCategory.CONTAINER && inside(e.getKey(), min, max)) return true;
        }
        for (BlockPos pos : spawners.near(dimension, cx, cz, radius).keySet()) {
            if (inside(pos, min, max)) return true;
        }
        for (Signal s : entities.near(dimension, (int) Math.round(cx), (int) Math.round(cz), radius)) {
            if (s.kind() == SignalKind.CHEST_MINECART && inside(s.pos(), min, max)) return true;
        }
        return false;
    }

    private static boolean inside(BlockPos pos, BlockPos min, BlockPos max) {
        return pos.getX() >= min.getX() && pos.getX() <= max.getX()
            && pos.getY() >= min.getY() && pos.getY() <= max.getY()
            && pos.getZ() >= min.getZ() && pos.getZ() <= max.getZ();
    }
}
