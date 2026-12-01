package com.stashhunter.stashhunter.looter;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;

public final class PackPlanner {
    private PackPlanner() {}

    private static boolean wholeLoot(InvItem i, Map<Integer, Integer> looted) {
        return looted.getOrDefault(i.slot(), 0) == i.count();
    }

    /** Empty shulker to pack into: wholly looted ones first, then own empty ones. */
    public static OptionalInt packingShulker(List<InvItem> inventory, LootLedger ledger) {
        Map<Integer, Integer> looted = ledger.lootedPerSlot(inventory);
        int ownEmpty = -1;
        for (InvItem i : inventory) {
            if (!i.shulker() || !i.emptyShulker()) continue;
            if (wholeLoot(i, looted)) return OptionalInt.of(i.slot());
            if (ownEmpty < 0 && looted.getOrDefault(i.slot(), 0) == 0) ownEmpty = i.slot();
        }
        return ownEmpty >= 0 ? OptionalInt.of(ownEmpty) : OptionalInt.empty();
    }

    /** Non-shulker slots that are entirely loot; mixed stacks stay in the inventory. */
    public static List<Integer> slotsToPack(List<InvItem> inventory, LootLedger ledger) {
        Map<Integer, Integer> looted = ledger.lootedPerSlot(inventory);
        List<Integer> out = new ArrayList<>();
        for (InvItem i : inventory) {
            if (!i.shulker() && wholeLoot(i, looted)) out.add(i.slot());
        }
        return out;
    }

    /** Wholly looted shulkers that are not empty; they go straight to the ender chest. */
    public static List<Integer> shulkersToStore(List<InvItem> inventory, LootLedger ledger) {
        Map<Integer, Integer> looted = ledger.lootedPerSlot(inventory);
        List<Integer> out = new ArrayList<>();
        for (InvItem i : inventory) {
            if (i.shulker() && !i.emptyShulker() && wholeLoot(i, looted)) out.add(i.slot());
        }
        return out;
    }

    public static boolean inventoryFull(List<InvItem> inventory) {
        Set<Integer> used = new HashSet<>();
        for (InvItem i : inventory) {
            if (i.slot() >= 0 && i.slot() <= 35) used.add(i.slot());
        }
        return used.size() >= 36;
    }
}
