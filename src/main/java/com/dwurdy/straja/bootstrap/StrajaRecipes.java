package com.dwurdy.straja.bootstrap;

import com.dwurdy.straja.StrajaMod;
import com.dwurdy.straja.adapter.in.crafting.SmithingForgeRecipe;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import java.util.function.Supplier;

/** Recipe serializers for #247 physical forging. */
public final class StrajaRecipes {
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, StrajaMod.MOD_ID);

    public static final Supplier<RecipeSerializer<SmithingForgeRecipe>> SMITHING_FORGE_SERIALIZER =
            RECIPE_SERIALIZERS.register("smithing_forge", SmithingForgeRecipe.Serializer::new);

    private StrajaRecipes() {}

    public static void register(IEventBus bus) {
        RECIPE_SERIALIZERS.register(bus);
    }
}
