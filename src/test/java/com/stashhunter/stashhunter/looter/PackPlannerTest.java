package com.stashhunter.stashhunter.looter;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class PackPlannerTest {
    private static InvItem item(int slot, String id, int count) {
        return new InvItem(slot, id, id, count, false, false);
    }

    private static InvItem shulker(int slot, String key, boolean empty) {
        return new InvItem(slot, "minecraft:blue_shulker_box", key, 1, true, empty);
    }

    @Test void lootedEmptyShulkerIsUsedBeforeOwn() {
        LootLedger l = new LootLedger(List.of(shulker(1, "own", true)));
        List<InvItem> inv = List.of(shulker(1, "own", true), shulker(20, "new", true));
        assertEquals(20, PackPlanner.packingShulker(inv, l).getAsInt());
    }

    @Test void ownEmptyShulkerIsFallback() {
        LootLedger l = new LootLedger(List.of(shulker(1, "own", true)));
        assertEquals(1, PackPlanner.packingShulker(List.of(shulker(1, "own", true)), l).getAsInt());
    }

    @Test void ownFilledShulkerIsNeverUsedOrStored() {
        LootLedger l = new LootLedger(List.of(shulker(1, "own", false)));
        List<InvItem> inv = List.of(shulker(1, "own", false));
        assertTrue(PackPlanner.packingShulker(inv, l).isEmpty());
        assertTrue(PackPlanner.shulkersToStore(inv, l).isEmpty());
        assertTrue(PackPlanner.slotsToPack(inv, l).isEmpty());
    }

    @Test void shulkersAreNeverPackedIntoShulkers() {
        LootLedger l = new LootLedger(List.of());
        List<InvItem> inv = List.of(shulker(5, "full", false), item(6, "minecraft:elytra", 1));
        assertEquals(List.of(6), PackPlanner.slotsToPack(inv, l));
        assertEquals(List.of(5), PackPlanner.shulkersToStore(inv, l));
    }

    @Test void onlyLootedSlotsArePacked() {
        LootLedger l = new LootLedger(List.of(item(0, "minecraft:diamond_pickaxe", 1), item(3, "minecraft:golden_apple", 10)));
        List<InvItem> inv = List.of(item(0, "minecraft:diamond_pickaxe", 1), item(3, "minecraft:golden_apple", 14),
            item(12, "minecraft:elytra", 1));
        assertEquals(List.of(12), PackPlanner.slotsToPack(inv, l));
    }

    @Test void fullMeansNoFreeMainOrHotbarSlot() {
        List<InvItem> inv = new ArrayList<>();
        for (int s = 0; s < 35; s++) inv.add(item(s, "minecraft:stone", 1));
        assertFalse(PackPlanner.inventoryFull(inv));
        inv.add(item(35, "minecraft:stone", 1));
        assertTrue(PackPlanner.inventoryFull(inv));
    }

    @Test void mixedStackIsNotPacked() {
        LootLedger l = new LootLedger(List.of(item(3, "minecraft:golden_apple", 10)));
        List<InvItem> inv = List.of(item(3, "minecraft:golden_apple", 15), item(4, "minecraft:elytra", 1));
        assertEquals(List.of(4), PackPlanner.slotsToPack(inv, l));
    }
}
