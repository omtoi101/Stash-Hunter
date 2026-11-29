package com.stashhunter.stashhunter.looter;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class ToolChoiceTest {
    @Test void pickaxePreferredForShulker() {
        List<HotbarItem> h = List.of(new HotbarItem(0, "minecraft:diamond_sword", false),
            new HotbarItem(4, "minecraft:iron_pickaxe", false));
        assertEquals(4, ToolChoice.forShulker(h).getAsInt());
    }

    @Test void noPickaxeUsesTheHand() {
        assertTrue(ToolChoice.forShulker(List.of()).isEmpty());
    }

    @Test void enderChestNeedsSilkTouchPickaxe() {
        assertTrue(ToolChoice.forEnderChest(List.of(new HotbarItem(1, "minecraft:diamond_pickaxe", false))).isEmpty());
        assertEquals(2, ToolChoice.forEnderChest(List.of(new HotbarItem(1, "minecraft:iron_pickaxe", false),
            new HotbarItem(2, "minecraft:diamond_pickaxe", true))).getAsInt());
    }
}
