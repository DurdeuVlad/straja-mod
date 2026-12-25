package com.dwurdy.straja.mixin;

import com.dwurdy.straja.compat.LivingIncomingDamageEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.MinecraftForge;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Fires {@link LivingIncomingDamageEvent} where NeoForge 1.21 fires its own. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityHurtMixin {
    @Unique
    private float straja$amount;

    @Inject(method = "hurt", cancellable = true, at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/world/entity/LivingEntity;isSleeping()Z"))
    private void straja$fireIncomingDamage(DamageSource source, float amount,
                                           CallbackInfoReturnable<Boolean> result) {
        var event = new LivingIncomingDamageEvent((LivingEntity) (Object) this, source, amount);
        if (MinecraftForge.EVENT_BUS.post(event)) {
            result.setReturnValue(false);
        }
        straja$amount = event.getAmount();
    }

    /** The next instruction group after the event, before the amount is used. */
    @ModifyVariable(method = "hurt", argsOnly = true, at = @At(value = "FIELD", ordinal = 0,
            opcode = Opcodes.PUTFIELD,
            target = "Lnet/minecraft/world/entity/LivingEntity;noActionTime:I"))
    private float straja$useChangedAmount(float amount) {
        return straja$amount;
    }
}
