package com.stashhunter.stashhunter.looter;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Tracks which part of each inventory stack was already ours at the start of a run. */
public final class LootLedger {
    private final Map<Integer, String> keys = new HashMap<>();
    private final Map<Integer, Integer> own = new HashMap<>();

    public LootLedger(List<InvItem> atStart) {
        for (InvItem i : atStart) {
            keys.put(i.slot(), i.key());
            own.put(i.slot(), i.count());
        }
    }

    /** Part of this stack that arrived during this run. Lowers the own share if own items were consumed. */
    public int looted(InvItem now) {
        String startKey = keys.get(now.slot());
        if (startKey == null) return now.count();
        if (!startKey.equals(now.key())) {
            own.put(now.slot(), 0);
            return now.count();
        }
        int share = own.get(now.slot());
        if (now.count() < share) {
            own.put(now.slot(), now.count());
            return 0;
        }
        return now.count() - share;
    }
}
