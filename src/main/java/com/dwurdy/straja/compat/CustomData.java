package com.dwurdy.straja.compat;

import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/**
 * The data mods keep on an item, without what the game itself keeps there.
 *
 * <p>1.21 has a separate {@code custom_data} component. On 1.20.1 both share
 * one tag, so this view leaves out the names the game uses. A copied document
 * must not take over the name, lore or damage of its original.</p>
 */
public final class CustomData {
    /** The keys the game moves out of the item tag when a world goes to 1.20.5 or newer. */
    private static final Set<String> GAME_KEYS = Set.of(
            "Damage", "RepairCost", "Unbreakable", "display", "HideFlags", "CustomModelData",
            "Enchantments", "StoredEnchantments", "AttributeModifiers", "CanDestroy", "CanPlaceOn",
            "BlockEntityTag", "BlockStateTag", "EntityTag", "Items", "Trim", "SkullOwner",
            "Potion", "CustomPotionEffects", "CustomPotionColor", "Effects", "effects",
            "pages", "filtered_pages", "title", "filtered_title", "author", "generation", "resolved",
            "map", "Decorations", "map_scale_direction", "map_to_lock", "Charged", "ChargedProjectiles",
            "Fireworks", "Explosion", "LodestonePos", "LodestoneDimension", "LodestoneTracked",
            "Recipes", "BucketVariantTag", "DebugProperty", "instrument",
            "NoAI", "Silent", "NoGravity", "Glowing", "Invulnerable", "Health", "Age", "Variant",
            "HuntingCooldown");

    private final CompoundTag tag;

    private CustomData(CompoundTag tag) {
        this.tag = tag;
    }

    /** The item's mod data, or null when it carries none. */
    public static CustomData get(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag()) return null;
        CompoundTag own = strip(stack.getTag());
        return own.isEmpty() ? null : new CustomData(own);
    }

    /** Replaces the item's mod data and leaves the game's own data alone. */
    public static void set(ItemStack stack, CompoundTag data) {
        CompoundTag next = stack.hasTag() ? stack.getTag().copy() : new CompoundTag();
        for (String key : Set.copyOf(next.getAllKeys())) {
            if (!GAME_KEYS.contains(key)) next.remove(key);
        }
        next.merge(strip(data));
        stack.setTag(next.isEmpty() ? null : next);
    }

    public static void update(ItemStack stack, Consumer<CompoundTag> change) {
        CustomData current = get(stack);
        CompoundTag data = current == null ? new CompoundTag() : current.copyTag();
        change.accept(data);
        set(stack, data);
    }

    /** The mod data inside a serialized item tag. */
    public static CompoundTag strip(CompoundTag itemTag) {
        CompoundTag own = itemTag.copy();
        for (String key : Set.copyOf(own.getAllKeys())) {
            if (GAME_KEYS.contains(key)) own.remove(key);
        }
        return own;
    }

    public CompoundTag copyTag() {
        return tag.copy();
    }
}
