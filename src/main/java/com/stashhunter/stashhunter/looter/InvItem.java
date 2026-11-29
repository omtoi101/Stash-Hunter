package com.stashhunter.stashhunter.looter;

/** One occupied player inventory slot (0-35). key = id plus component hash. */
public record InvItem(int slot, String id, String key, int count, boolean shulker, boolean emptyShulker) {}
