package com.stashhunter.stashhunter.looter;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.enchantment.Enchantments;

/** Turns the player's inventory (slots 0-35, armor and offhand left out) into the looter's pure types. Client thread only. */
public final class InventoryView {
    private InventoryView() {}

    public static String id(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    /**
     * Id plus a hash of the stack's components, durability left out: a tool that wears while the
     * looter uses it is still the same own tool.
     */
    public static String key(ItemStack stack) {
        int components = stack.getComponentsPatch().forget(type -> type == DataComponents.DAMAGE).hashCode();
        return id(stack) + "#" + Integer.toHexString(components);
    }

    public static boolean isShulker(ItemStack stack) {
        return LootFilter.isShulkerBox(id(stack));
    }

    public static boolean isEmptyShulker(ItemStack stack) {
        ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
        return contents == null || contents.nonEmptyItemCopyStream().findAny().isEmpty();
    }

    /** All non-empty stacks in slots 0-35. */
    public static List<InvItem> read(Inventory inventory) {
        List<InvItem> out = new ArrayList<>();
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty()) continue;
            boolean shulker = isShulker(stack);
            out.add(new InvItem(slot, id(stack), key(stack), stack.getCount(), shulker, shulker && isEmptyShulker(stack)));
        }
        return out;
    }

    public static List<HotbarItem> hotbar(Inventory inventory) {
        List<HotbarItem> out = new ArrayList<>();
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty()) continue;
            boolean silk = stack.getEnchantments().keySet().stream().anyMatch(e -> e.is(Enchantments.SILK_TOUCH));
            out.add(new HotbarItem(slot, id(stack), silk));
        }
        return out;
    }

    /** Whether some of this stack still fits into slots 0-35. */
    public static boolean roomFor(Inventory inventory, ItemStack stack) {
        for (int slot = 0; slot < 36; slot++) {
            ItemStack s = inventory.getItem(slot);
            if (s.isEmpty()) return true;
            if (ItemStack.isSameItemSameComponents(s, stack) && s.getCount() < s.getMaxStackSize()) return true;
        }
        return false;
    }

    /** First slot 0-35 holding an item with this id, or -1. */
    public static int find(Inventory inventory, String itemId) {
        for (int slot = 0; slot < 36; slot++) {
            ItemStack s = inventory.getItem(slot);
            if (!s.isEmpty() && id(s).equals(itemId)) return slot;
        }
        return -1;
    }
}
