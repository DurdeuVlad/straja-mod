package com.dwurdy.straja.compat;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.Cancelable;

/**
 * Damage about to hit a living entity: after the difficulty changed the
 * amount, before shields, armor and the short immunity after a hit.
 *
 * <p>NeoForge 1.21 has this event. Forge 1.20.1 has LivingAttackEvent, which
 * fires before the difficulty is applied and cannot change the amount, and
 * LivingHurtEvent, which skips blocked hits and cannot stop the knockback.
 * Neither can tell whether a hit is lethal and stop it cleanly, so
 * {@code LivingEntityHurtMixin} fires this one at the same place.</p>
 */
@Cancelable
public class LivingIncomingDamageEvent extends LivingEvent {
    private final DamageSource source;
    private float amount;

    public LivingIncomingDamageEvent(LivingEntity entity, DamageSource source, float amount) {
        super(entity);
        this.source = source;
        this.amount = amount;
    }

    public DamageSource getSource() { return source; }
    public float getAmount() { return amount; }
    public void setAmount(float amount) { this.amount = amount; }
}
