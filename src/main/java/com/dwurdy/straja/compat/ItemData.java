package com.dwurdy.straja.compat;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

/** Item names, lore, book pages and contents, which 1.21 keeps in item components. */
public final class ItemData {
    private ItemData() {}

    public static void addLore(ItemStack stack, Component line) {
        CompoundTag display = stack.getOrCreateTagElement(ItemStack.TAG_DISPLAY);
        ListTag lore = display.getList(ItemStack.TAG_LORE, Tag.TAG_STRING);
        lore.add(StringTag.valueOf(Component.Serializer.toJson(line)));
        display.put(ItemStack.TAG_LORE, lore);
    }

    public static void writeBook(ItemStack stack, String title, String author, List<Component> pages) {
        CompoundTag tag = stack.getOrCreateTag();
        // Longer titles make the client show "Invalid book tag".
        tag.putString("title", title.length() > 32 ? title.substring(0, 32) : title);
        tag.putString("author", author);
        ListTag list = new ListTag();
        for (Component page : pages) list.add(StringTag.valueOf(Component.Serializer.toJson(page)));
        tag.put("pages", list);
        tag.putBoolean("resolved", true);
    }

    public static boolean hasBook(ItemStack stack) {
        return stack.hasTag() && stack.getTag().contains("pages", Tag.TAG_LIST);
    }

    /** What a shulker box or another block with an inventory carries as an item. */
    public static List<ItemStack> containerItems(ItemStack stack) {
        CompoundTag block = BlockItem.getBlockEntityData(stack);
        return block == null ? List.of() : items(block);
    }

    /** What a bundle carries. */
    public static List<ItemStack> bundleItems(ItemStack stack) {
        return stack.getTag() == null || !(stack.getItem() instanceof net.minecraft.world.item.BundleItem)
                ? List.of() : items(stack.getTag());
    }

    private static List<ItemStack> items(CompoundTag holder) {
        List<ItemStack> out = new ArrayList<>();
        for (Tag entry : holder.getList("Items", Tag.TAG_COMPOUND)) {
            ItemStack item = ItemStack.of((CompoundTag) entry);
            if (!item.isEmpty()) out.add(item);
        }
        return out;
    }
}
