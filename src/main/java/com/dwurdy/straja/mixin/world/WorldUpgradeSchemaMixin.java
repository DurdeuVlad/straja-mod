package com.dwurdy.straja.mixin.world;

import com.mojang.datafixers.schemas.Schema;
import com.mojang.datafixers.types.templates.TypeTemplate;
import com.dwurdy.straja.adapter.in.npc.WorldUpgradeEntities;
import net.minecraft.util.datafix.schemas.V1460;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;
import java.util.function.Supplier;

/**
 * Tells Minecraft's world upgrade that Straja's officials exist.
 *
 * <p>The upgrade only understands entities from its own list. One unknown entity
 * makes it skip every entity stored with it in the same chunk, vanilla ones
 * included: armor, held items, item frames and dropped items lose their
 * enchantments, names and damage. There is no event for this and the list is built
 * before mods register anything, so a mixin is the only way in. Every later version
 * copies the list of this one (Minecraft 1.13), which is older than any world this
 * mod can be in.
 */
@Mixin(V1460.class)
abstract class WorldUpgradeSchemaMixin {
    /** Registers an entity that wears armor and holds items. */
    @Shadow
    protected static void registerMob(Schema schema, Map<String, Supplier<TypeTemplate>> map, String name) {
        throw new AssertionError();
    }

    @Inject(method = "registerEntities", at = @At("RETURN"))
    private void straja$addEntities(Schema schema,
            CallbackInfoReturnable<Map<String, Supplier<TypeTemplate>>> result) {
        WorldUpgradeEntities.IDS.forEach(id -> registerMob(schema, result.getReturnValue(), id));
    }
}
