package com.stashhunter.stashhunter.structures;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.stashhunter.stashhunter.signals.EntitySignalIndex;
import com.stashhunter.stashhunter.signals.SignalKind;
import com.stashhunter.stashhunter.utils.StashBlockIndex;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class SeedEvidenceTest {
    private static final String DIM = "Overworld";
    // The 5×5 chunks around start chunk (10, 10), y -64 … 0.
    private static final BlockPos MIN = new BlockPos(8 * 16, -64, 8 * 16);
    private static final BlockPos MAX = new BlockPos(12 * 16 + 15, 0, 12 * 16 + 15);

    private final StashBlockIndex<SignalKind> signals = new StashBlockIndex<>(100);
    private final EntitySignalIndex entities = new EntitySignalIndex(100);
    private final StashBlockIndex<Boolean> spawners = new StashBlockIndex<>(100);
    private final SeedEvidence evidence = new SeedEvidence(DIM, signals, entities, spawners);

    private boolean found() {
        return evidence.hasEvidence(StructureKind.ANCIENT_CITY, MIN, MAX);
    }

    private void block(BlockPos pos, SignalKind kind) {
        signals.update(DIM, pos.getX() >> 4, pos.getZ() >> 4, Map.of(pos, kind));
    }

    @Test
    void containerInsideAreaAndHeightCounts() {
        block(new BlockPos(MAX.getX(), -30, MIN.getZ()), SignalKind.CHEST);
        assertTrue(found());
    }

    @Test
    void containerAboveHeightRangeOrOutsideAreaDoesNotCount() {
        block(new BlockPos(160, 1, 160), SignalKind.CHEST);
        block(new BlockPos(MAX.getX() + 1, -30, 160), SignalKind.BARREL);
        assertFalse(found());
    }

    @Test
    void otherSignalKindsDoNotCount() {
        block(new BlockPos(160, -30, 160), SignalKind.SHULKER_BOX);
        block(new BlockPos(176, -30, 160), SignalKind.BED);
        assertFalse(found());
    }

    @Test
    void spawnerCounts() {
        BlockPos pos = new BlockPos(MIN.getX(), -64, MAX.getZ());
        spawners.update(DIM, pos.getX() >> 4, pos.getZ() >> 4, Map.of(pos, Boolean.TRUE));
        assertTrue(found());
    }

    @Test
    void chestMinecartCountsButOtherEntitiesDoNot() {
        entities.update(DIM, List.of(new EntitySignalIndex.Seen(new UUID(0, 1), new BlockPos(170, -20, 170), SignalKind.BOAT)),
            key -> false);
        assertFalse(found());
        entities.update(DIM, List.of(new EntitySignalIndex.Seen(new UUID(0, 2), new BlockPos(170, -20, 170),
            SignalKind.CHEST_MINECART)), key -> false);
        assertTrue(found());
    }

    @Test
    void otherDimensionDoesNotCount() {
        BlockPos pos = new BlockPos(160, -30, 160);
        signals.update("Nether", pos.getX() >> 4, pos.getZ() >> 4, Map.of(pos, SignalKind.CHEST));
        assertFalse(found());
    }
}
