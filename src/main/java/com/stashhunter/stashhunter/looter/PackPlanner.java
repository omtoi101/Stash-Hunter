package com.stashhunter.stashhunter.looter;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;

public final class PackPlanner {
    private PackPlanner() {}

    /** Empty shulker to pack into: looted ones first, then own empty ones. */
    public static OptionalInt packingShulker(List<InvItem> inventory, LootLedger ledger) {
        int ownEmpty = -1;
        for (InvItem i : inventory) {
            if (!i.shulker() || !i.emptyShulker()) continue;
            if (ledger.looted(i) > 0) return OptionalInt.of(i.slot());
            if (ownEmpty < 0) ownEmpty = i.slot();
        }
        return ownEmpty >= 0 ? OptionalInt.of(ownEmpty) : OptionalInt.empty();
    }

    /** Slots holding looted non-shulker items. */
    public static List<Integer> slotsToPack(List<InvItem> inventory, LootLedger ledger) {
        List<Integer> out = new ArrayList<>();
        for (InvItem i : inventory) {
            if (!i.shulker() && ledger.looted(i) > 0) out.add(i.slot());
        }
        return out;
    }

    /** Looted shulkers that are not empty; they go straight to the ender chest. */
    public static List<Integer> shulkersToStore(List<InvItem> inventory, LootLedger ledger) {
        List<Integer> out = new ArrayList<>();
        for (InvItem i : inventory) {
            if (i.shulker() && !i.emptyShulker() && ledger.looted(i) > 0) out.add(i.slot());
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
