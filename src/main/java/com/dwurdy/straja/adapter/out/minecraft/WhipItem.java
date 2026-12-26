package com.dwurdy.straja.adapter.out.minecraft;

import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.EquipmentSlot;
import java.util.UUID;
import com.google.common.collect.Multimap;
import com.google.common.collect.ImmutableMultimap;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;

/** Native hit feedback for the service whip; permission remains in CustodyService. */
public final class WhipItem extends Item {
    public static final double ATTACK_SPEED_BONUS = 2.0D;
    private static final UUID ATTACK_SPEED_ID = UUID.fromString("5b0f7a37-1f0c-4f0d-9a53-6c1a8e1c7d21");

    private final Multimap<Attribute, AttributeModifier> mainHandModifiers =
            ImmutableMultimap.of(Attributes.ATTACK_SPEED, new AttributeModifier(ATTACK_SPEED_ID,
                    "Whip attack speed", ATTACK_SPEED_BONUS, AttributeModifier.Operation.ADDITION));

    public WhipItem(Properties properties) {
        super(properties);
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
        return slot == EquipmentSlot.MAINHAND ? mainHandModifiers : super.getDefaultAttributeModifiers(slot);
    }

    public static Properties properties() {
        return new Properties().stacksTo(1).rarity(Rarity.UNCOMMON);
    }

    /** Applies the whip's high-impact, low-damage hit feedback on the server. */
    public static void animateHit(net.minecraft.server.level.ServerPlayer attacker,
                                  LivingEntity target) {
        if (attacker.level().isClientSide()) return;

        applyKnockback(attacker, target);
        attacker.swing(InteractionHand.MAIN_HAND, true);
        attacker.level().playSound(null, target.blockPosition(), SoundEvents.PLAYER_ATTACK_STRONG,
                SoundSource.PLAYERS, 0.8F, 0.85F);
    }

    /** Most damage a hit does to a player. */
    public static float maxDamage() {
        return (float) policies().whipDamage;
    }

    private static com.dwurdy.straja.domain.model.StrajaPolicies policies() {
        var runtime = com.dwurdy.straja.bootstrap.StrajaRuntime.get();
        return runtime == null ? new com.dwurdy.straja.domain.model.StrajaPolicies() : runtime.policies();
    }

    private static void applyKnockback(LivingEntity attacker, LivingEntity target) {
        double strength = policies().whipKnockback;
        if (strength <= 0) return;
        // LivingEntity.knockback takes where the hit comes from, not where the target goes.
        double x = attacker.getX() - target.getX();
        double z = attacker.getZ() - target.getZ();
        if (x * x + z * z < 1.0E-6D) {
            float radians = attacker.getYRot() * ((float) Math.PI / 180F);
            x = Math.sin(radians);
            z = -Math.cos(radians);
        }
        target.knockback(strength, x, z);
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        // Player targets are handled by StrajaEvents so converted lethal hits
        // get the same response and the effect is never applied twice. Mobs do
        // not enter that custody path, but still receive the whip's knockback.
        if (!target.level().isClientSide()
                && !(target instanceof net.minecraft.server.level.ServerPlayer)) {
            applyKnockback(attacker, target);
        }
        return true;
    }
}
