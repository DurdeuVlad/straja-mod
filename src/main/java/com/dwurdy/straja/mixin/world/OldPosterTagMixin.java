package com.dwurdy.straja.mixin.world;

import com.dwurdy.straja.adapter.out.minecraft.MinecraftPosterBoard;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Keeps wanted posters from a Minecraft 1.20.1 world known as posters. Without their
 * tag the board hangs new ones over them and never takes the old ones down.
 *
 * <p>Forge 1.20.1 saves this data under {@code ForgeData}. NeoForge only reads
 * {@code NeoForgeData} and drops the rest on the next save, so it has to be picked up
 * while the old entity is being read. No event shows that data.
 */
@Mixin(Entity.class)
abstract class OldPosterTagMixin {
    @Inject(method = "load", at = @At("TAIL"))
    private void straja$keepPosterTag(CompoundTag saved, CallbackInfo ci) {
        MinecraftPosterBoard.adoptTagFrom1201((Entity) (Object) this, saved);
    }
}
