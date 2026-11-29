package com.stashhunter.stashhunter.looter;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class LootFilterTest {
    @Test void whitelistTakesOnlyListedItems() {
        Set<String> loot = Set.of("minecraft:elytra");
        assertTrue(LootFilter.wanted("minecraft:elytra", LootMode.WHITELIST, loot, Set.of()));
        assertFalse(LootFilter.wanted("minecraft:dirt", LootMode.WHITELIST, loot, Set.of()));
    }

    @Test void blacklistTakesAllButIgnored() {
        Set<String> ign = Set.of("minecraft:dirt");
        assertFalse(LootFilter.wanted("minecraft:dirt", LootMode.BLACKLIST, Set.of(), ign));
        assertTrue(LootFilter.wanted("minecraft:cobweb", LootMode.BLACKLIST, Set.of(), ign));
    }

    @Test void defaultLootListHasAllSeventeenShulkers() {
        long n = LootFilter.DEFAULT_LOOT_LIST.stream().filter(LootFilter::isShulkerBox).count();
        assertEquals(17, n);
        assertTrue(LootFilter.DEFAULT_LOOT_LIST.contains("minecraft:shulker_box"));
        assertTrue(LootFilter.DEFAULT_LOOT_LIST.contains("minecraft:netherite_hoe"));
        assertTrue(LootFilter.DEFAULT_LOOT_LIST.contains("minecraft:diamond_shovel"));
        assertEquals(LootFilter.DEFAULT_LOOT_LIST.size(), new HashSet<>(LootFilter.DEFAULT_LOOT_LIST).size());
        assertEquals(18, LootFilter.DEFAULT_IGNORE_LIST.size());
        assertTrue(LootFilter.DEFAULT_IGNORE_LIST.contains("minecraft:wheat_seeds"));
    }

    @Test void everyColoredShulkerIsAShulkerBox() {
        assertTrue(LootFilter.isShulkerBox("minecraft:lime_shulker_box"));
        assertTrue(LootFilter.isShulkerBox("minecraft:shulker_box"));
        assertFalse(LootFilter.isShulkerBox("minecraft:shulker_shell"));
    }
}
