package com.stashhunter.stashhunter.structures;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.stashhunter.stashhunter.signals.SignalKind;
import com.stashhunter.stashhunter.utils.StashBlockIndex;
import java.util.Map;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class SeedEvidenceTest {
    private static final String DIM = "Overworld";
    // An ancient city box: radius 96 around block (168, 168), y -64 … 0.
    private static final BlockPos MIN = new BlockPos(72, -64, 72);
    private static final BlockPos MAX = new BlockPos(264, 0, 264);

    private final StashBlockIndex<SignalKind> signals = new StashBlockIndex<>(100);
    private final StashBlockIndex<Boolean> spawners = new StashBlockIndex<>(100);
    private final SeedEvidence evidence = new SeedEvidence(DIM, signals, spawners);

    private boolean found() {
        return evidence.hasEvidence(StructureKind.ANCIENT_CITY, MIN, MAX);
    }

    private void block(BlockPos pos, SignalKind kind) {
        signals.update(DIM, pos.getX() >> 4, pos.getZ() >> 4, Map.of(pos, kind));
    }

    private void spawner(BlockPos pos) {
        spawners.update(DIM, pos.getX() >> 4, pos.getZ() >> 4, Map.of(pos, Boolean.TRUE));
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
    void dungeonChestsNextToAPhantomStartAreNoEvidence() {
        spawner(new BlockPos(160, -30, 160));
        block(new BlockPos(164, -30, 164), SignalKind.CHEST);
        block(new BlockPos(157, -30, 160), SignalKind.CHEST);
        assertFalse(found());
    }

    @Test
    void spawnerOutsideTheBoxStillMarksADungeonChest() {
        spawner(new BlockPos(MAX.getX() + 3, -30, 160));
        block(new BlockPos(MAX.getX(), -30, 160), SignalKind.CHEST);
        assertFalse(found());
    }

    @Test
    void containerFartherThanSixBlocksFromASpawnerCounts() {
        spawner(new BlockPos(160, -30, 160));
        block(new BlockPos(167, -30, 160), SignalKind.CHEST);
        assertTrue(found());
    }

    @Test
    void spawnerAloneIsNoEvidence() {
        spawner(new BlockPos(160, -30, 160));
        assertFalse(found());
    }

    @Test
    void fortressSpawnerIsEvidence() {
        BlockPos pos = new BlockPos(160, 70, 160);
        spawners.update("Nether", pos.getX() >> 4, pos.getZ() >> 4, Map.of(pos, Boolean.TRUE));
        SeedEvidence nether = new SeedEvidence("Nether", signals, spawners);
        assertTrue(nether.hasEvidence(StructureKind.FORTRESS, new BlockPos(72, 30, 72), new BlockPos(264, 100, 264)));
    }

    @Test
    void otherDimensionDoesNotCount() {
        BlockPos pos = new BlockPos(160, -30, 160);
        signals.update("Nether", pos.getX() >> 4, pos.getZ() >> 4, Map.of(pos, SignalKind.CHEST));
        assertFalse(found());
    }
}
