package com.stashhunter.stashhunter.utils;

import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.utils.player.Rotations;
import meteordevelopment.meteorclient.utils.world.BlockUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Opens containers and reads what an open container menu holds. Client thread only. */
public final class ContainerReader {
    private ContainerReader() {}

    public static final Set<Block> INDEXABLE = Set.copyOf(Config.storageBlocks);

    public static boolean isIndexable(BlockState state) {
        return INDEXABLE.contains(state.getBlock());
    }

    public static boolean isStorageMenu(AbstractContainerMenu menu) {
        return menu instanceof ChestMenu || menu instanceof ShulkerBoxMenu;
    }

    /** The container's contents as an index entry (player inventory slots left out), stamped now. */
    public static ChestIndex.Entry read(AbstractContainerMenu menu, BlockPos pos, BlockState state, String dimension) {
        List<ChestIndex.Stack> stacks = new ArrayList<>();
        int slots = 0;
        for (Slot slot : menu.slots) {
            if (slot.container == MeteorClient.mc.player.getInventory()) continue;
            slots++;
            if (slot.hasItem()) stacks.add(toStack(slot.getItem()));
        }
        BlockPos pair = otherHalf(pos, state, slots);
        return ChestIndex.entry(dimension, toPos(pos), pair != null ? toPos(pair) : null,
            BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString(), slots, Instant.now(), stacks);
    }

    // Both halves of a double chest share one 54-slot menu.
    public static BlockPos otherHalf(BlockPos pos, BlockState state, int slots) {
        if (slots <= 27 || !(state.getBlock() instanceof ChestBlock) || state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) return null;
        return pos.relative(ChestBlock.getConnectedDirection(state));
    }

    /** Right-clicks the block, looking at it first if asked. */
    public static void click(BlockPos target, boolean lookAt) {
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(target), BlockUtils.getDirection(target), target, false);
        Runnable click = () -> BlockUtils.interact(hit, InteractionHand.MAIN_HAND, true);
        if (lookAt) Rotations.rotate(Rotations.getYaw(target), Rotations.getPitch(target), click);
        else click.run();
    }

    private static ChestIndex.Stack toStack(ItemStack stack) {
        ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
        List<ChestIndex.Stack> inner = contents == null ? null
            : contents.nonEmptyItemCopyStream().map(s -> new ChestIndex.Stack(itemId(s), s.getCount(), null, null)).toList();
        Component name = stack.getCustomName();
        return new ChestIndex.Stack(itemId(stack), stack.getCount(), name != null ? name.getString() : null, inner);
    }

    private static String itemId(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    private static ChestIndex.Pos toPos(BlockPos pos) {
        return new ChestIndex.Pos(pos.getX(), pos.getY(), pos.getZ());
    }
}
