package com.stashhunter.stashhunter.looter;

import static meteordevelopment.meteorclient.MeteorClient.mc;

import com.stashhunter.stashhunter.utils.ContainerReader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;

/** What the storage looter finds in the world: loot targets, ender chests, placement spots. Client thread only. */
public final class LootArea {
    private LootArea() {}

    /**
     * Containers at the stash's positions if given (and any is still a container), else all within
     * radius of feet. Ender chests are not indexable, so never a target.
     */
    public static List<LootTarget> targets(Optional<Set<BlockPos>> stash, BlockPos feet, int radius) {
        List<LootTarget> out = new ArrayList<>();
        stash.ifPresent(positions -> positions.forEach(pos -> addTarget(out, pos)));
        if (out.isEmpty()) forEachBlockEntity(feet, radius, be -> addTarget(out, be.getBlockPos()));
        return out;
    }

    public static LootTarget target(BlockPos pos, BlockState state) {
        BlockPos pair = state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE
            ? pos.relative(ChestBlock.getConnectedDirection(state)).immutable() : null;
        return new LootTarget(pos.immutable(), pair, state.getBlock() instanceof ShulkerBoxBlock);
    }

    private static void addTarget(List<LootTarget> out, BlockPos pos) {
        BlockState state = mc.level.getBlockState(pos);
        if (ContainerReader.isIndexable(state)) out.add(target(pos, state));
    }

    /** The nearest ender chest block within radius of feet, or null. */
    public static BlockPos nearestEnderChest(BlockPos feet, int radius) {
        BlockPos[] best = {null};
        forEachBlockEntity(feet, radius, be -> {
            if (be instanceof EnderChestBlockEntity && (best[0] == null || be.getBlockPos().distSqr(feet) < best[0].distSqr(feet))) {
                best[0] = be.getBlockPos();
            }
        });
        return best[0];
    }

    public static BlockPos center(List<LootTarget> targets) {
        long x = 0, y = 0, z = 0;
        for (LootTarget t : targets) {
            x += t.pos().getX();
            y += t.pos().getY();
            z += t.pos().getZ();
        }
        int n = Math.max(1, targets.size());
        return new BlockPos((int) (x / n), (int) (y / n), (int) (z / n));
    }

    private static void forEachBlockEntity(BlockPos center, int radius, Consumer<BlockEntity> consumer) {
        long maxSq = (long) radius * radius;
        for (int cx = (center.getX() - radius) >> 4; cx <= (center.getX() + radius) >> 4; cx++) {
            for (int cz = (center.getZ() - radius) >> 4; cz <= (center.getZ() + radius) >> 4; cz++) {
                LevelChunk chunk = mc.level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                for (BlockEntity be : List.copyOf(chunk.getBlockEntities().values())) {
                    if (be.getBlockPos().distSqr(center) <= maxSq) consumer.accept(be);
                }
            }
        }
    }

    /**
     * The nearest spot in reach to set a block down: a full top face below (not a clickable block,
     * which would open instead), air on the spot and above it, no liquid, not inside the player.
     */
    public static Optional<BlockPos> placeSpot(Set<BlockPos> badSpots) {
        Set<BlockPos> blocked = new HashSet<>(badSpots);
        AABB box = mc.player.getBoundingBox();
        for (int x = (int) Math.floor(box.minX); x <= (int) Math.floor(box.maxX); x++) {
            for (int y = (int) Math.floor(box.minY); y <= (int) Math.floor(box.maxY); y++) {
                for (int z = (int) Math.floor(box.minZ); z <= (int) Math.floor(box.maxZ); z++) {
                    blocked.add(new BlockPos(x, y, z));
                }
            }
        }
        int reach = Math.max(1, (int) Math.floor(mc.player.blockInteractionRange()) - 1);
        PlaceSpot.Grid grid = new PlaceSpot.Grid() {
            @Override
            public boolean solid(int x, int y, int z) {
                BlockPos p = new BlockPos(x, y, z);
                BlockState s = mc.level.getBlockState(p);
                return s.isFaceSturdy(mc.level, p, Direction.UP) && !BlockUtils.isClickable(s.getBlock())
                    && mc.player.isWithinBlockInteractionRange(p, 0);
            }

            @Override
            public boolean air(int x, int y, int z) {
                return mc.level.getBlockState(new BlockPos(x, y, z)).isAir();
            }

            @Override
            public boolean liquid(int x, int y, int z) {
                return !mc.level.getFluidState(new BlockPos(x, y, z)).isEmpty();
            }
        };
        return PlaceSpot.find(grid, mc.player.blockPosition(), reach, blocked);
    }
}
