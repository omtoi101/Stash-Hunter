package com.stashhunter.stashhunter.looter;

import java.util.List;

/** Everything the looter knows in one tick. {@code targets} is already ordered. */
public record LootObservation(
    boolean dead,
    boolean dimensionChanged,
    boolean disconnected,
    boolean strangerNear,
    boolean combatDamage,
    boolean shulkerToStore,
    boolean enderChestUsable,
    boolean enderChestFull,
    boolean inventoryFull,
    boolean packingShulker,
    boolean lootedLooseItems,
    List<LootTarget> targets,
    boolean nextInReach,
    boolean baritone) {}
