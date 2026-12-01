package com.stashhunter.stashhunter.looter;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class PlaceSpotTest {
    /** Flat world: solid for y <= 0, air above; overrides via sets. */
    private static class TestGrid implements PlaceSpot.Grid {
        final Set<BlockPos> solid = new HashSet<>(), liquid = new HashSet<>(), notAir = new HashSet<>();
        final int floorY;
        TestGrid(int floorY) { this.floorY = floorY; }
        public boolean solid(int x, int y, int z) { return solid.contains(new BlockPos(x, y, z)) || y <= floorY; }
        public boolean liquid(int x, int y, int z) { return liquid.contains(new BlockPos(x, y, z)); }
        public boolean air(int x, int y, int z) {
            BlockPos p = new BlockPos(x, y, z);
            return !solid(x, y, z) && !notAir.contains(p); // liquid is independent, so the liquid rule is tested on its own
        }
    }

    private static final BlockPos FEET = new BlockPos(0, 1, 0);
    private static final Set<BlockPos> PLAYER = Set.of(FEET, FEET.above());

    @Test void spotNeedsFloorAndHeadroom() {
        TestGrid g = new TestGrid(-50);               // no floor anywhere near
        g.solid.add(new BlockPos(1, 0, 0));           // single floor block
        g.notAir.add(new BlockPos(1, 2, 0));          // but no headroom above spot (1,1,0)
        assertTrue(PlaceSpot.find(g, FEET, 1, PLAYER).isEmpty());
        g.notAir.clear();
        assertEquals(Optional.of(new BlockPos(1, 1, 0)), PlaceSpot.find(g, FEET, 1, PLAYER));
    }

    @Test void spotNeverInLiquidOrPlayer() {
        Set<BlockPos> target = Set.of(new BlockPos(1, 1, 0));
        Set<BlockPos> others = new HashSet<>();                  // block every candidate except the target
        for (int x = -1; x <= 1; x++) for (int y = 0; y <= 2; y++) for (int z = -1; z <= 1; z++) others.add(new BlockPos(x, y, z));
        others.removeAll(target);
        others.addAll(PLAYER);
        assertEquals(Optional.of(new BlockPos(1, 1, 0)), PlaceSpot.find(new TestGrid(0), FEET, 1, others));
        for (int dy : new int[] {0, 1, -1}) {                    // liquid at spot, above and below separately
            TestGrid g = new TestGrid(0);
            g.liquid.add(new BlockPos(1, 1 + dy, 0));
            assertTrue(PlaceSpot.find(g, FEET, 1, others).isEmpty(), "liquid dy=" + dy);
        }
        assertFalse(PlaceSpot.find(new TestGrid(0), FEET, 1, PLAYER).map(PLAYER::contains).orElse(false));
    }

    @Test void reachBoundaryIsInclusive() {
        TestGrid g = new TestGrid(-50);
        g.solid.add(new BlockPos(3, 0, 0));                     // spot (3,1,0) at exactly reach 3
        assertEquals(Optional.of(new BlockPos(3, 1, 0)), PlaceSpot.find(g, FEET, 3, PLAYER));
        assertTrue(PlaceSpot.find(g, FEET, 2, PLAYER).isEmpty());
    }

    @Test void nearestSpotWins() {
        TestGrid g = new TestGrid(0);
        BlockPos p = PlaceSpot.find(g, FEET, 4, PLAYER).orElseThrow();
        assertEquals(new BlockPos(-1, 1, 0), p);      // dist 1, first in x,y,z tie order
    }

    @Test void noSpotInReachIsEmpty() {
        TestGrid g = new TestGrid(-50);
        assertTrue(PlaceSpot.find(g, FEET, 3, PLAYER).isEmpty());
    }

    @Test void blockedSpotsAreSkipped() {
        TestGrid g = new TestGrid(0);
        Set<BlockPos> blocked = new HashSet<>(PLAYER);
        blocked.add(new BlockPos(-1, 1, 0));
        assertEquals(new BlockPos(0, 1, -1), PlaceSpot.find(g, FEET, 4, blocked).orElseThrow());
    }
}
