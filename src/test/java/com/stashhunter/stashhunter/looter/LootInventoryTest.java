package com.stashhunter.stashhunter.looter;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class LootInventoryTest {
    private static InvItem item(int slot, String id, int count) {
        return new InvItem(slot, id, id, count, false, false);
    }

    private static InvItem shulker(int slot, String key, boolean empty) {
        return new InvItem(slot, "minecraft:red_shulker_box", key, 1, true, empty);
    }

    @Test void ownEnderChestNeverBecomesLootAfterPlacingAndPickingUp() {
        List<InvItem> start = List.of(item(0, LootInventory.ENDER_CHEST, 1));
        LootLedger l = new LootLedger(LootInventory.forLedger(start));
        // placed: gone from the inventory
        assertEquals(0, LootInventory.leftoverStacks(LootInventory.forLedger(List.of()), l));
        // picked up again
        List<InvItem> after = LootInventory.forLedger(List.of(item(5, LootInventory.ENDER_CHEST, 1)));
        assertTrue(PackPlanner.slotsToPack(after, l).isEmpty());
        assertEquals(0, LootInventory.leftoverStacks(after, l));
    }

    @Test void mixedAndWholeLootStacksAreLeftovers() {
        LootLedger l = new LootLedger(List.of(item(0, "minecraft:golden_apple", 3), item(1, "minecraft:bread", 10)));
        List<InvItem> inv = List.of(item(0, "minecraft:golden_apple", 8), item(1, "minecraft:bread", 10),
            item(2, "minecraft:elytra", 1));
        assertEquals(2, LootInventory.leftoverStacks(inv, l));
    }

    @Test void nothingLootedNoLeftovers() {
        List<InvItem> inv = List.of(item(0, "minecraft:bread", 10));
        assertEquals(0, LootInventory.leftoverStacks(inv, new LootLedger(inv)));
    }

    @Test void countsByIdAndShulkers() {
        List<InvItem> inv = List.of(item(0, "minecraft:bread", 10), item(3, "minecraft:bread", 5),
            shulker(4, "a", true), shulker(5, "b", false));
        assertEquals(15, LootInventory.count(inv, "minecraft:bread"));
        assertEquals(2, LootInventory.shulkers(inv));
    }
}
