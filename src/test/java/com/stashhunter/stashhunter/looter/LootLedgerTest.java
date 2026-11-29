package com.stashhunter.stashhunter.looter;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class LootLedgerTest {
    private static InvItem item(int slot, String id, int count) {
        return new InvItem(slot, id, id, count, false, false);
    }

    @Test void emptySlotFilledIsAllLoot() {
        LootLedger l = new LootLedger(List.of());
        assertEquals(3, l.looted(item(4, "minecraft:elytra", 3)));
    }

    @Test void lootMergedIntoOwnStackCountsOnlyTheExtra() {
        LootLedger l = new LootLedger(List.of(item(2, "minecraft:golden_apple", 10)));
        assertEquals(5, l.looted(item(2, "minecraft:golden_apple", 15)));
    }

    @Test void consumedOwnItemsLowerTheOwnShare() {
        LootLedger l = new LootLedger(List.of(item(2, "minecraft:golden_apple", 10)));
        assertEquals(0, l.looted(item(2, "minecraft:golden_apple", 7)));
        assertEquals(5, l.looted(item(2, "minecraft:golden_apple", 12)));
    }

    @Test void differentKeyInSlotIsAllLoot() {
        LootLedger l = new LootLedger(List.of(item(2, "minecraft:dirt", 10)));
        assertEquals(1, l.looted(item(2, "minecraft:elytra", 1)));
    }
}
