package com.stashhunter.stashhunter.looter;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class TargetOrderTest {
    private static LootTarget chest(int x, int y, int z) { return new LootTarget(new BlockPos(x, y, z), null, false); }
    private static LootTarget shulker(int x, int y, int z) { return new LootTarget(new BlockPos(x, y, z), null, true); }

    @Test void shulkersComeFirstThenByDistance() {
        LootTarget near = chest(1, 0, 0), far = chest(10, 0, 0), farShulker = shulker(20, 0, 0), nearShulker = shulker(5, 0, 0);
        List<LootTarget> out = TargetOrder.order(BlockPos.ZERO, List.of(far, farShulker, near, nearShulker), Set.of());
        assertEquals(List.of(nearShulker, farShulker, near, far), out);
    }

    @Test void handledTargetsAreSkipped() {
        LootTarget a = chest(1, 0, 0), b = chest(2, 0, 0);
        assertEquals(List.of(b), TargetOrder.order(BlockPos.ZERO, List.of(a, b), Set.of(a.pos())));
    }

    @Test void otherHalfOfDoubleChestIsSkipped() {
        BlockPos left = new BlockPos(1, 0, 0), right = new BlockPos(2, 0, 0);
        LootTarget other = new LootTarget(right, left, false);
        assertTrue(TargetOrder.order(BlockPos.ZERO, List.of(other), Set.of(left)).isEmpty());
    }

    @Test void sameDoubleChestAppearsOnlyOnce() {
        BlockPos left = new BlockPos(1, 0, 0), right = new BlockPos(2, 0, 0);
        List<LootTarget> out = TargetOrder.order(BlockPos.ZERO,
            List.of(new LootTarget(right, left, false), new LootTarget(left, right, false)), Set.of());
        assertEquals(1, out.size());
        assertEquals(left, out.get(0).pos());
    }

    @Test void oneSidedPairIsNotOpenedTwice() {
        BlockPos left = new BlockPos(1, 0, 0), right = new BlockPos(2, 0, 0);
        List<LootTarget> out = TargetOrder.order(BlockPos.ZERO,
            List.of(new LootTarget(left, right, false), new LootTarget(right, null, false)), Set.of());
        assertEquals(1, out.size());
    }
}
