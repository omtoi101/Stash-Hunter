package com.stashhunter.stashhunter.looter;

import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;

/** Finds the nearest spot to place a shulker box: air, air above, solid floor, no liquids. */
public final class PlaceSpot {
    private PlaceSpot() {}

    public interface Grid {
        boolean solid(int x, int y, int z);
        boolean air(int x, int y, int z);
        boolean liquid(int x, int y, int z);
    }

    public static Optional<BlockPos> find(Grid grid, BlockPos feet, int reach, Set<BlockPos> blocked) {
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        long maxSq = (long) reach * reach;
        for (int x = feet.getX() - reach; x <= feet.getX() + reach; x++) {
            for (int y = feet.getY() - reach; y <= feet.getY() + reach; y++) {
                for (int z = feet.getZ() - reach; z <= feet.getZ() + reach; z++) {
                    long dx = x - feet.getX(), dy = y - feet.getY(), dz = z - feet.getZ();
                    double d = dx * dx + dy * dy + dz * dz;
                    if (d > maxSq || d >= bestDist) continue; // strict: first in x,y,z order wins ties
                    if (!grid.air(x, y, z) || !grid.air(x, y + 1, z) || !grid.solid(x, y - 1, z)) continue;
                    // liquid at the spot, above it, or below it (the floor) is rejected
                    if (grid.liquid(x, y, z) || grid.liquid(x, y + 1, z) || grid.liquid(x, y - 1, z)) continue;
                    BlockPos p = new BlockPos(x, y, z);
                    if (blocked.contains(p)) continue;
                    best = p;
                    bestDist = d;
                }
            }
        }
        return Optional.ofNullable(best);
    }
}
