package com.stashhunter.stashhunter.looter;

import java.util.List;
import java.util.Map;

/** Small counts over an inventory snapshot for the storage looter. Pure. */
public final class LootInventory {
    public static final String ENDER_CHEST = "minecraft:ender_chest";

    private LootInventory() {}

    /**
     * The snapshot the ledger sees: ender chests left out. The looter places and picks up its own
     * ender chest; seen by the ledger, the picked-up one would count as loot and get packed.
     */
    public static List<InvItem> forLedger(List<InvItem> inventory) {
        return inventory.stream().filter(i -> !ENDER_CHEST.equals(i.id())).toList();
    }

    /** Slots holding looted items (wholly or mixed with own ones): what's left after the run. */
    public static int leftoverStacks(List<InvItem> inventory, LootLedger ledger) {
        Map<Integer, Integer> looted = ledger.lootedPerSlot(inventory);
        int n = 0;
        for (InvItem i : inventory) {
            if (looted.getOrDefault(i.slot(), 0) > 0) n++;
        }
        return n;
    }

    /** Total count of items with this id. */
    public static int count(List<InvItem> inventory, String id) {
        int n = 0;
        for (InvItem i : inventory) {
            if (i.id().equals(id)) n += i.count();
        }
        return n;
    }

    /** Total count of shulker boxes of any color. */
    public static int shulkers(List<InvItem> inventory) {
        int n = 0;
        for (InvItem i : inventory) {
            if (i.shulker()) n += i.count();
        }
        return n;
    }
}
