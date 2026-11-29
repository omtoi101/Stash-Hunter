package com.stashhunter.stashhunter.looter;

import java.util.List;
import java.util.OptionalInt;

public final class ToolChoice {
    private ToolChoice() {}

    private static boolean pickaxe(HotbarItem h) {
        return h.id().endsWith("_pickaxe");
    }

    public static OptionalInt forShulker(List<HotbarItem> hotbar) {
        for (HotbarItem h : hotbar) if (pickaxe(h)) return OptionalInt.of(h.slot());
        return OptionalInt.empty();
    }

    public static OptionalInt forEnderChest(List<HotbarItem> hotbar) {
        for (HotbarItem h : hotbar) if (pickaxe(h) && h.silkTouch()) return OptionalInt.of(h.slot());
        return OptionalInt.empty();
    }
}
