package com.stashhunter.stashhunter.looter;

import net.minecraft.core.BlockPos;

/** A container to loot. {@code pair} is the other half of a double chest, or null. */
public record LootTarget(BlockPos pos, BlockPos pair, boolean shulker) {}
