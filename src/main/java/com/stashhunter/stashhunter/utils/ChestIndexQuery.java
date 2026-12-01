package com.stashhunter.stashhunter.utils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * The rows of the chest-index window: one per container and item (lying in the container) or per
 * container, shulker box and item (inside a shulker box). Pure logic, no Minecraft classes.
 */
public final class ChestIndexQuery {
    private static final String NAMESPACE = "minecraft:";

    public enum Sort { COUNT, DISTANCE, ITEM }

    /** shulkerName is null for items lying in the container (and for an unnamed shulker box). distance is NaN when unknown. */
    public record Row(ChestIndex.Entry entry, String item, int count, String shulkerName, boolean inShulker, double distance) {}

    private ChestIndexQuery() {}

    /**
     * query matches the item id (substring, with or without "minecraft:") or the name of the shulker box
     * the item is in, ignoring case; empty matches everything. dimension is the player's dimension
     * (null: unknown): only containers there get a distance from player, all others NaN, which sorts
     * last. Restricting the containers to one dimension is up to the caller. COUNT sorts descending,
     * DISTANCE and ITEM ascending. At most limit rows.
     */
    public static List<Row> rows(Collection<ChestIndex.Entry> entries, String query, boolean shulkersOnly, String dimension,
                                 ChestIndex.Pos player, Sort sort, int limit) {
        String needle = strip(query == null ? "" : query.trim().toLowerCase(Locale.ROOT));
        List<Row> rows = new ArrayList<>();
        for (ChestIndex.Entry entry : entries) {
            double distance = dimension != null && dimension.equals(entry.dimension()) && player != null ? distance(entry.pos(), player) : Double.NaN;
            if (!shulkersOnly) {
                for (ChestIndex.ItemCount item : entry.items()) {
                    if (idMatches(item.id(), needle)) rows.add(new Row(entry, item.id(), item.count(), null, false, distance));
                }
            }
            for (ChestIndex.Shulker shulker : entry.shulkers()) {
                boolean nameMatches = !needle.isEmpty() && shulker.name() != null && shulker.name().toLowerCase(Locale.ROOT).contains(needle);
                for (ChestIndex.ItemCount item : shulker.items()) {
                    if (nameMatches || idMatches(item.id(), needle)) {
                        rows.add(new Row(entry, item.id(), item.count(), shulker.name(), true, distance));
                    }
                }
            }
        }
        Comparator<Row> byItem = Comparator.comparing(Row::item);
        Comparator<Row> order = switch (sort) {
            case COUNT -> Comparator.comparingInt(Row::count).reversed().thenComparing(byItem);
            // Double.compare puts NaN after every number.
            case DISTANCE -> Comparator.comparingDouble(Row::distance).thenComparing(byItem);
            case ITEM -> byItem.thenComparing(Comparator.comparingInt(Row::count).reversed());
        };
        rows.sort(order);
        return rows.size() > limit ? new ArrayList<>(rows.subList(0, Math.max(0, limit))) : rows;
    }

    private static boolean idMatches(String id, String needle) {
        return needle.isEmpty() || strip(id.toLowerCase(Locale.ROOT)).contains(needle);
    }

    private static String strip(String id) {
        return id.startsWith(NAMESPACE) ? id.substring(NAMESPACE.length()) : id;
    }

    private static double distance(ChestIndex.Pos a, ChestIndex.Pos b) {
        double dx = a.x() - b.x(), dy = a.y() - b.y(), dz = a.z() - b.z();
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
