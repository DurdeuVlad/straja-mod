package com.dwurdy.straja.adapter.in.crafting;

import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.Container;
import net.minecraft.util.GsonHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.RegistryAccess;
import com.google.gson.JsonObject;
import com.dwurdy.straja.compat.CustomData;
import com.dwurdy.straja.bootstrap.StrajaRecipes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;

/**
 * #247 — forge recipe type. Behaves like {@code smithing_transform} but
 * stamps the produced stack with a {@code StrajaForgePending} marker plus a
 * serialized snapshot of the exemplar (template slot). The roll itself is
 * deferred to the take — the marker is what lets the take-hook tell "this
 * stack is a fresh forge result" apart from any other copy of the item,
 * and it survives every delivery path (normal take, shift-click, hopper).
 * The exemplar snapshot is refunded when the pending marker resolves, so a
 * genuine reference inspires unlimited copies on every take path.
 */
public class SmithingForgeRecipe extends SmithingTransformRecipe {
    public static final String PENDING_KEY = "StrajaForgePending";
    public static final String EXEMPLAR_KEY = "StrajaForgeExemplar";

    /** Own field copies — the parent's are package-private. */
    private final Ingredient templateIngredient;
    private final Ingredient baseIngredient;
    private final Ingredient additionIngredient;
    private final ItemStack resultStack;

    public SmithingForgeRecipe(ResourceLocation id, Ingredient template, Ingredient base,
                               Ingredient addition, ItemStack result) {
        super(id, template, base, addition, result);
        this.templateIngredient = template;
        this.baseIngredient = base;
        this.additionIngredient = addition;
        this.resultStack = result;
    }

    @Override
    public ItemStack assemble(Container input, RegistryAccess registries) {
        ItemStack out = super.assemble(input, registries);
        ItemStack exemplar = input.getItem(0);
        CustomData.update(out, tag -> {
            tag.putString(PENDING_KEY, "1");
            if (!exemplar.isEmpty()) {
                tag.put(EXEMPLAR_KEY, exemplar.save(new CompoundTag()));
            }
        });
        return out;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return StrajaRecipes.SMITHING_FORGE_SERIALIZER.get();
    }

    public static class Serializer implements RecipeSerializer<SmithingForgeRecipe> {
        @Override
        public SmithingForgeRecipe fromJson(ResourceLocation id, JsonObject json) {
            return new SmithingForgeRecipe(id,
                    Ingredient.fromJson(GsonHelper.getNonNull(json, "template")),
                    Ingredient.fromJson(GsonHelper.getNonNull(json, "base")),
                    Ingredient.fromJson(GsonHelper.getNonNull(json, "addition")),
                    ShapedRecipe.itemStackFromJson(GsonHelper.getAsJsonObject(json, "result")));
        }

        @Override
        public SmithingForgeRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buffer) {
            return new SmithingForgeRecipe(id, Ingredient.fromNetwork(buffer),
                    Ingredient.fromNetwork(buffer), Ingredient.fromNetwork(buffer), buffer.readItem());
        }

        @Override
        public void toNetwork(FriendlyByteBuf buffer, SmithingForgeRecipe recipe) {
            recipe.templateIngredient.toNetwork(buffer);
            recipe.baseIngredient.toNetwork(buffer);
            recipe.additionIngredient.toNetwork(buffer);
            buffer.writeItem(recipe.resultStack);
        }
    }
}
