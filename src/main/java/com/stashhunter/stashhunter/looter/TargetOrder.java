package com.stashhunter.stashhunter.looter;

import java.util.*;
import net.minecraft.core.BlockPos;

/** Orders loot targets: shulkers first, then nearest to the player; double chests only once. */
public final class TargetOrder {
    private TargetOrder() {}

    private static int cmpPos(BlockPos a, BlockPos b) {
        int c = Integer.compare(a.getX(), b.getX());
        if (c == 0) c = Integer.compare(a.getY(), b.getY());
        if (c == 0) c = Integer.compare(a.getZ(), b.getZ());
        return c;
    }

    public static List<LootTarget> order(BlockPos player, Collection<LootTarget> targets, Set<BlockPos> handled) {
        Comparator<LootTarget> cmp = Comparator
            .comparing((LootTarget t) -> !t.shulker())
            .thenComparingDouble(t -> t.pos().distSqr(player))
            .thenComparing(LootTarget::pos, TargetOrder::cmpPos);
        List<LootTarget> sorted = new ArrayList<>(targets);
        sorted.sort(cmp);
        List<LootTarget> out = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        for (LootTarget t : sorted) {
            if (handled.contains(t.pos()) || (t.pair() != null && handled.contains(t.pair()))) continue;
            if (seen.contains(t.pos()) || (t.pair() != null && seen.contains(t.pair()))) continue;
            seen.add(t.pos());
            if (t.pair() != null) seen.add(t.pair());
            out.add(t);
        }
        return out;
    }
}
