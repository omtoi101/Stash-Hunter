package com.stashhunter.stashhunter.utils;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChestIndexQueryTest {
    private static final String OVERWORLD = "minecraft:overworld";
    private static final String NETHER = "minecraft:the_nether";
    private static final ChestIndex.Pos ORIGIN = new ChestIndex.Pos(0, 64, 0);

    private static ChestIndex.Entry entry(String dimension, ChestIndex.Pos pos, List<ChestIndex.ItemCount> items,
                                          List<ChestIndex.Shulker> shulkers) {
        return new ChestIndex.Entry(dimension, pos, null, "minecraft:chest", 27, "2026-01-01T00:00:00Z", items, shulkers);
    }

    private static ChestIndex.ItemCount item(String id, int count) {
        return new ChestIndex.ItemCount(id, count);
    }

    private static List<ChestIndexQuery.Row> all(List<ChestIndex.Entry> entries, String query, boolean shulkersOnly,
                                                 String dimension, ChestIndexQuery.Sort sort, int limit) {
        return ChestIndexQuery.rows(entries, query, shulkersOnly, dimension, ORIGIN, sort, limit);
    }

    private static List<ChestIndex.Entry> sample() {
        ChestIndex.Shulker kit = new ChestIndex.Shulker("minecraft:shulker_box", "PvP Kit",
            List.of(item("minecraft:elytra", 1), item("minecraft:golden_apple", 12)));
        return List.of(
            entry(OVERWORLD, new ChestIndex.Pos(10, 64, 0), List.of(item("minecraft:diamond_block", 5), item("minecraft:dirt", 64)), List.of(kit)),
            entry(OVERWORLD, new ChestIndex.Pos(100, 64, 0), List.of(item("minecraft:netherite_ingot", 3)), List.of()));
    }

    @Test
    void emptyQueryListsEveryItemRow() {
        List<ChestIndexQuery.Row> rows = all(sample(), "", false, OVERWORLD, ChestIndexQuery.Sort.COUNT, 500);
        // 2 + 2 in the shulker box + 1
        assertEquals(5, rows.size());
        assertEquals(1, rows.stream().filter(r -> r.item().equals("minecraft:elytra")).count());
    }

    @Test
    void queryMatchesIdWithOrWithoutNamespace() {
        for (String query : List.of("diamond", "minecraft:diamond", "  DIAMOND ")) {
            List<ChestIndexQuery.Row> rows = all(sample(), query, false, OVERWORLD, ChestIndexQuery.Sort.COUNT, 500);
            assertEquals(1, rows.size(), query);
            assertEquals("minecraft:diamond_block", rows.getFirst().item());
            assertFalse(rows.getFirst().inShulker());
        }
    }

    @Test
    void queryMatchesShulkerName() {
        List<ChestIndexQuery.Row> rows = all(sample(), "kit", false, OVERWORLD, ChestIndexQuery.Sort.ITEM, 500);
        assertEquals(2, rows.size());
        assertTrue(rows.stream().allMatch(ChestIndexQuery.Row::inShulker));
        assertTrue(rows.stream().allMatch(r -> "PvP Kit".equals(r.shulkerName())));
        assertEquals("minecraft:elytra", rows.getFirst().item());
    }

    @Test
    void shulkersOnlyKeepsRowsInsideShulkers() {
        List<ChestIndexQuery.Row> rows = all(sample(), "", true, OVERWORLD, ChestIndexQuery.Sort.COUNT, 500);
        assertEquals(2, rows.size());
        assertTrue(rows.stream().allMatch(ChestIndexQuery.Row::inShulker));
    }

    @Test
    void otherDimensionHasNoDistanceAndSortsLast() {
        List<ChestIndex.Entry> entries = new ArrayList<>(sample());
        entries.add(entry(NETHER, new ChestIndex.Pos(1, 64, 0), List.of(item("minecraft:ancient_debris", 8)), List.of()));
        List<ChestIndexQuery.Row> rows = all(entries, "", false, OVERWORLD, ChestIndexQuery.Sort.DISTANCE, 500);
        ChestIndexQuery.Row last = rows.getLast();
        assertEquals("minecraft:ancient_debris", last.item());
        assertTrue(Double.isNaN(last.distance()));
        assertEquals(10.0, rows.getFirst().distance(), 1e-9);
        assertEquals(100.0, rows.stream().filter(r -> r.item().equals("minecraft:netherite_ingot")).findFirst().orElseThrow().distance(), 1e-9);
        // Without a known player dimension nothing has a distance.
        assertTrue(all(entries, "", false, null, ChestIndexQuery.Sort.DISTANCE, 500).stream().allMatch(r -> Double.isNaN(r.distance())));
    }

    @Test
    void defaultSortIsCountDescending() {
        List<ChestIndexQuery.Row> rows = all(sample(), "", false, OVERWORLD, ChestIndexQuery.Sort.COUNT, 500);
        List<Integer> counts = rows.stream().map(ChestIndexQuery.Row::count).toList();
        assertEquals(List.of(64, 12, 5, 3, 1), counts);
    }

    @Test
    void limitCapsTheRows() {
        List<ChestIndexQuery.Row> rows = all(sample(), "", false, OVERWORLD, ChestIndexQuery.Sort.COUNT, 3);
        assertEquals(3, rows.size());
        assertEquals(64, rows.getFirst().count());
    }
}
