package com.stashhunter.stashhunter.looter;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class LootSummary {
    private int containers;
    private int shulkers;
    private int leftStacks;
    private final Map<String, Integer> taken = new LinkedHashMap<>();

    public void containerEmptied() { containers++; }

    public void shulkerStored() { shulkers++; }

    public void taken(String itemId, int count) { taken.merge(itemId, count, Integer::sum); }

    public void leftInInventory(int stacks) { leftStacks = stacks; }

    public List<String> lines() {
        List<String> out = new ArrayList<>();
        out.add("Looted " + containers + " containers, stored " + shulkers + " shulker boxes.");
        if (!taken.isEmpty()) {
            List<Map.Entry<String, Integer>> sorted = new ArrayList<>(taken.entrySet());
            sorted.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
            StringBuilder sb = new StringBuilder("Most items: ");
            for (int i = 0; i < Math.min(5, sorted.size()); i++) {
                if (i > 0) sb.append(", ");
                String id = sorted.get(i).getKey();
                if (id.startsWith("minecraft:")) id = id.substring("minecraft:".length());
                sb.append(sorted.get(i).getValue()).append("x ").append(id);
            }
            out.add(sb.toString());
        }
        if (leftStacks > 0) out.add(leftStacks + " looted stacks are still in your inventory.");
        return out;
    }
}
