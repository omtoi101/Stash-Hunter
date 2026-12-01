package com.stashhunter.stashhunter.looter;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class LootSummaryTest {
    @Test void summaryNamesTopFiveItems() {
        LootSummary s = new LootSummary();
        s.containerEmptied();
        s.containerEmptied();
        s.shulkerStored();
        s.taken("minecraft:elytra", 9);
        s.taken("minecraft:a", 8);
        s.taken("minecraft:b", 7);
        s.taken("minecraft:c", 6);
        s.taken("minecraft:d", 5);
        s.taken("minecraft:e", 1);
        s.taken("minecraft:elytra", 1);
        List<String> lines = s.lines();
        assertEquals("Looted 2 containers, stored 1 shulker boxes.", lines.get(0));
        assertEquals("Most items: 10x elytra, 8x a, 7x b, 6x c, 5x d", lines.get(1));
        assertEquals(2, lines.size());
    }

    @Test void leftoverLineOnlyWhenSomethingIsLeft() {
        LootSummary s = new LootSummary();
        assertEquals(List.of("Looted 0 containers, stored 0 shulker boxes."), s.lines());
        s.leftInInventory(3);
        assertEquals("3 looted stacks are still in your inventory.", s.lines().get(s.lines().size() - 1));
    }
}
