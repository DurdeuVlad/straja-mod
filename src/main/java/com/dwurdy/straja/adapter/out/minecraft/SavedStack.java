package com.dwurdy.straja.adapter.out.minecraft;

import com.mojang.serialization.Dynamic;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.item.ItemStack;

/** Reads the item stacks Straja keeps in its own files, such as parcels and prisoners' belongings. */
public final class SavedStack {
    private static final int DATA_VERSION_1_20_1 = 3465;

    private SavedStack() {}

    /**
     * {@code count} items of the stack saved as {@code snbt}; plain ones when
     * the text is missing or unreadable, empty when the item does not exist.
     */
    static ItemStack read(HolderLookup.Provider registries, String itemId, int count, String snbt) {
        if (snbt != null && !snbt.isBlank()) {
            try {
                ItemStack saved = read(registries, TagParser.parseTag(snbt));
                if (!saved.isEmpty()) return saved.copyWithCount(count);
            } catch (Exception ignored) {
                // Unreadable text: a plain stack below.
            }
        }
        ResourceLocation id = ResourceLocation.tryParse(itemId);
        return BuiltInRegistries.ITEM.getOptional(id)
                .map(item -> new ItemStack(item, count)).orElse(ItemStack.EMPTY);
    }

    public static ItemStack read(HolderLookup.Provider registries, CompoundTag tag) {
        return ItemStack.parse(registries, currentFormat(tag)).orElse(ItemStack.EMPTY);
    }

    /**
     * Minecraft 1.20.5 changed how a stack is saved: "Count" became "count" and
     * "tag" became "components". It converts its own files, but not the text in
     * a mod's files, and reads an old stack as one plain item. Straja for 1.20.1
     * writes the old form, so a stack from such a world goes through Minecraft's
     * own conversion here. Its "Count" tells the old form.
     */
    private static CompoundTag currentFormat(CompoundTag tag) {
        if (!tag.contains("Count", Tag.TAG_ANY_NUMERIC) || tag.contains("count")) return tag;
        return (CompoundTag) DataFixers.getDataFixer().update(References.ITEM_STACK,
                new Dynamic<Tag>(NbtOps.INSTANCE, tag.copy()), DATA_VERSION_1_20_1,
                SharedConstants.getCurrentVersion().getDataVersion().getVersion()).getValue();
    }
}
