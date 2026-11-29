package com.stashhunter.stashhunter.looter;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Tracks how many items per key were already ours at the start of a run. Own items are a budget per key,
 * not per slot, so moving them between slots never turns them into loot.
 */
public final class LootLedger {
    private final Map<String, Integer> ownBudget = new HashMap<>();

    public LootLedger(List<InvItem> atStart) {
        for (InvItem i : atStart) ownBudget.merge(i.key(), i.count(), Integer::sum);
    }

    /**
     * Slot to looted count for the current inventory. The own budget of each key is allocated to that key's
     * slots in ascending slot order (hotbar first); the remainder is loot. A budget larger than the current
     * total drops permanently to that total (consumed own items never become free loot).
     */
    public Map<Integer, Integer> lootedPerSlot(List<InvItem> inventory) {
        Map<String, Integer> totals = new HashMap<>();
        for (InvItem i : inventory) totals.merge(i.key(), i.count(), Integer::sum);
        for (Map.Entry<String, Integer> e : ownBudget.entrySet()) {
            e.setValue(Math.min(e.getValue(), totals.getOrDefault(e.getKey(), 0)));
        }
        Map<String, Integer> remaining = new HashMap<>(ownBudget);
        List<InvItem> sorted = new ArrayList<>(inventory);
        sorted.sort(Comparator.comparingInt(InvItem::slot));
        Map<Integer, Integer> out = new HashMap<>();
        for (InvItem i : sorted) {
            int rem = remaining.getOrDefault(i.key(), 0);
            int own = Math.min(rem, i.count());
            remaining.put(i.key(), rem - own);
            out.put(i.slot(), i.count() - own);
        }
        return out;
    }
}
