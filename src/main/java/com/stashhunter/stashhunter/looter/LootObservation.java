package com.stashhunter.stashhunter.looter;

import java.util.List;
import net.minecraft.core.BlockPos;

/**
 * Everything the looter knows in one tick. {@code targets} is already ordered. {@code enderChestOutOfReach}
 * is a known ender chest block the player has to walk to before storing (no Baritone), or null.
 */
public record LootObservation(
    boolean dead,
    boolean dimensionChanged,
    boolean disconnected,
    boolean strangerNear,
    boolean combatDamage,
    boolean shulkerToStore,
    boolean enderChestUsable,
    BlockPos enderChestOutOfReach,
    boolean enderChestFull,
    boolean inventoryFull,
    boolean packingShulker,
    boolean lootedLooseItems,
    List<LootTarget> targets,
    boolean nextInReach,
    boolean baritone) {}
