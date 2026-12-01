package com.stashhunter.stashhunter.looter;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class LootFilter {
    private static final String[] COLORS = {"white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray",
        "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black"};
    private static final String[] GEAR = {"helmet", "chestplate", "leggings", "boots", "sword", "pickaxe", "axe", "shovel", "hoe"};

    public static final List<String> DEFAULT_LOOT_LIST = buildLoot();
    public static final List<String> DEFAULT_IGNORE_LIST = List.of(
        "dirt", "stone", "cobblestone", "cobbled_deepslate", "deepslate", "granite", "diorite", "andesite", "tuff",
        "netherrack", "gravel", "sand", "rotten_flesh", "bone", "string", "spider_eye", "poisonous_potato", "wheat_seeds"
    ).stream().map(s -> "minecraft:" + s).toList();

    private LootFilter() {}

    private static List<String> buildLoot() {
        List<String> l = new ArrayList<>();
        l.add("shulker_box");
        for (String c : COLORS) l.add(c + "_shulker_box");
        l.add("netherite_ingot");
        l.add("netherite_scrap");
        l.add("netherite_block");
        for (String g : GEAR) l.add("netherite_" + g);
        l.add("diamond_block");
        for (String g : GEAR) l.add("diamond_" + g);
        l.addAll(List.of("elytra", "totem_of_undying", "enchanted_golden_apple", "golden_apple", "enchanted_book",
            "end_crystal", "beacon", "nether_star"));
        return l.stream().map(s -> "minecraft:" + s).toList();
    }

    public static boolean wanted(String itemId, LootMode mode, Set<String> lootList, Set<String> ignoreList) {
        return mode == LootMode.WHITELIST ? lootList.contains(itemId) : !ignoreList.contains(itemId);
    }

    public static boolean isShulkerBox(String itemId) {
        return itemId != null && (itemId.equals("minecraft:shulker_box") || itemId.endsWith("_shulker_box"));
    }
}
