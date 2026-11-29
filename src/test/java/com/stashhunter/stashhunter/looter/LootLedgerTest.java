package com.stashhunter.stashhunter.looter;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class LootLedgerTest {
    private static int looted(LootLedger l, InvItem i) {
        return l.lootedPerSlot(List.of(i)).get(i.slot());
    }

    private static InvItem item(int slot, String id, int count) {
        return new InvItem(slot, id, id, count, false, false);
    }

    @Test void emptySlotFilledIsAllLoot() {
        LootLedger l = new LootLedger(List.of());
        assertEquals(3, looted(l, item(4, "minecraft:elytra", 3)));
    }

    @Test void lootMergedIntoOwnStackCountsOnlyTheExtra() {
        LootLedger l = new LootLedger(List.of(item(2, "minecraft:golden_apple", 10)));
        assertEquals(5, looted(l, item(2, "minecraft:golden_apple", 15)));
    }

    @Test void consumedOwnItemsLowerTheOwnShare() {
        LootLedger l = new LootLedger(List.of(item(2, "minecraft:golden_apple", 10)));
        assertEquals(0, looted(l, item(2, "minecraft:golden_apple", 7)));
        assertEquals(5, looted(l, item(2, "minecraft:golden_apple", 12)));
    }

    @Test void differentKeyInSlotIsAllLoot() {
        LootLedger l = new LootLedger(List.of(item(2, "minecraft:dirt", 10)));
        assertEquals(1, looted(l, item(2, "minecraft:elytra", 1)));
    }

    @Test void ownItemMovedToAnotherSlotIsNotLoot() {
        LootLedger l = new LootLedger(List.of(item(0, "minecraft:elytra", 1)));
        assertEquals(0, looted(l, item(20, "minecraft:elytra", 1)));
    }

    @Test void hotbarSwapKeepsOwnItemsOwn() {
        InvItem pick = item(0, "minecraft:diamond_pickaxe", 1);
        InvItem box = new InvItem(15, "minecraft:blue_shulker_box", "box", 1, true, true);
        LootLedger l = new LootLedger(List.of(pick, box));
        Map<Integer, Integer> m = l.lootedPerSlot(List.of(item(15, "minecraft:diamond_pickaxe", 1),
            new InvItem(0, "minecraft:blue_shulker_box", "box", 1, true, true)));
        assertEquals(0, m.get(0));
        assertEquals(0, m.get(15));
    }
}
