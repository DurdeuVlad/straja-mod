package com.dwurdy.straja.bootstrap;

import net.minecraftforge.registries.RegisterEvent;
import net.minecraftforge.common.crafting.CraftingHelper;
import com.dwurdy.straja.adapter.in.crafting.ExemplarIngredient;
import com.dwurdy.straja.StrajaMod;
import com.dwurdy.straja.adapter.in.crafting.SmithingForgeRecipe;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import java.util.function.Supplier;

/** Recipe serializer and ingredient for #247 physical forging. */
public final class StrajaRecipes {
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, StrajaMod.MOD_ID);

    public static final Supplier<RecipeSerializer<SmithingForgeRecipe>> SMITHING_FORGE_SERIALIZER =
            RECIPE_SERIALIZERS.register("smithing_forge", SmithingForgeRecipe.Serializer::new);

    private StrajaRecipes() {}

    public static void register(IEventBus bus) {
        bus.addListener((RegisterEvent event) -> event.register(Registries.RECIPE_SERIALIZER,
                registry -> CraftingHelper.register(
                        new ResourceLocation(StrajaMod.MOD_ID, "exemplar"), ExemplarIngredient.SERIALIZER)));
        RECIPE_SERIALIZERS.register(bus);
    }
}
