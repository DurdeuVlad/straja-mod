package com.dwurdy.straja.adapter.in.npc;

import com.dwurdy.straja.StrajaMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.function.Supplier;

/**
 * Native Straja NPC. Server-authoritative: the role is an explicit persistent
 * field, never derived from the display name or position. All interactions are
 * routed through {@link NpcInteractionService} which applies the same
 * permission checks as the command layer and presents role-specific clickable
 * chat actions when a player interacts.
 */
public class StrajaNpcEntity extends PathfinderMob {
    public static final String TYPE_NAME = "straja_npc";

    private static final EntityDataAccessor<String> ROLE_ID =
            SynchedEntityData.defineId(StrajaNpcEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> SKIN =
            SynchedEntityData.defineId(StrajaNpcEntity.class, EntityDataSerializers.STRING);

    public StrajaNpcEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setNoAi(true);
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.MOVEMENT_SPEED, 0.0)
                .add(Attributes.ATTACK_DAMAGE, 4.0)
                .add(Attributes.FOLLOW_RANGE, 48.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    /**
     * Spawns an NPC entity with the given role and optional skin/display name.
     * Registry registration stays with the caller — the command path registers
     * the role directly while the cloner tool applies a captured template.
     */
    public static StrajaNpcEntity spawn(ServerLevel level, double x, double y, double z,
                                        String role, String skin, String displayName) {
        var entity = new StrajaNpcEntity(NPC.get(), level);
        entity.setPos(x, y, z);
        entity.setRoleId(role);
        if (NpcRoles.PATRULIER.equals(role)) {
            // The spawn point IS the declared patrol post — persisted in the
            // entity's own save data so it survives restart.
            entity.setPost(x, y, z);
        }
        if (skin != null) entity.setSkin(skin);
        if (displayName != null) entity.setCustomName(Component.literal(displayName));
        level.addFreshEntity(entity);
        return entity;
    }

    /** The bound patrol post — NaN when the NPC was never assigned one. */
    private double postX = Double.NaN;
    private double postY = Double.NaN;
    private double postZ = Double.NaN;

    public void setPost(double x, double y, double z) {
        this.postX = x;
        this.postY = y;
        this.postZ = z;
    }

    public boolean hasPost() {
        return !Double.isNaN(postX);
    }

    public double postX() { return hasPost() ? postX : getX(); }
    public double postY() { return hasPost() ? postY : getY(); }
    public double postZ() { return hasPost() ? postZ : getZ(); }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ROLE_ID, "");
        builder.define(SKIN, "default");
    }

    public String getRoleId() {
        return this.entityData.get(ROLE_ID);
    }

    public void setRoleId(String roleId) {
        this.entityData.set(ROLE_ID, roleId == null ? "" : roleId);
        // The patrulier is the institution's force: it thinks and moves.
        // Every desk role stays the deliberate motionless surface.
        boolean patrol = NpcRoles.PATRULIER.equals(roleId);
        setNoAi(!patrol);
        var speed = getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.setBaseValue(patrol ? 0.3 : 0.0);
        // Assigning the role binds the post where the officer stands — a
        // patrol officer without a post must never gain a mobile
        // jurisdiction. A persisted post (readAdditionalSaveData) overwrites
        // this right after, so the binding is only the default.
        if (patrol && !hasPost()) setPost(getX(), getY(), getZ());
    }

    /** Without a name of its own an official carries the name of its role. */
    @Override
    protected Component getTypeName() {
        String role = getRoleId();
        return role.isEmpty() ? super.getTypeName() : Component.translatable("straja.npc.role." + role);
    }

    @Override
    public boolean shouldShowName() {
        return true;
    }

    /** Turns the whole body towards a point. */
    public void face(net.minecraft.world.phys.Vec3 target) {
        double dx = target.x - getX(), dz = target.z - getZ();
        if (dx * dx + dz * dz < 0.01) return;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        setYRot(yaw);
        setYHeadRot(yaw);
        setYBodyRot(yaw);
    }

    @Override
    public void tick() {
        super.tick();
        // Desk officials have no AI; they turn to whoever walks up to them.
        if (!level().isClientSide && isNoAi() && tickCount % 5 == 0) {
            Player near = level().getNearestPlayer(this, 5);
            if (near != null && !near.isSpectator()) face(near.position());
        }
    }

    public String getSkin() {
        return this.entityData.get(SKIN);
    }

    public void setSkin(String skin) {
        this.entityData.set(SKIN, skin == null ? "default" : skin);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("StrajaRole", getRoleId());
        tag.putString("StrajaSkin", getSkin());
        if (hasPost()) {
            tag.putDouble("StrajaPostX", postX);
            tag.putDouble("StrajaPostY", postY);
            tag.putDouble("StrajaPostZ", postZ);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setRoleId(tag.getString("StrajaRole"));
        setSkin(tag.getString("StrajaSkin"));
        if (tag.contains("StrajaPostX")) {
            setPost(tag.getDouble("StrajaPostX"), tag.getDouble("StrajaPostY"),
                    tag.getDouble("StrajaPostZ"));
        }
        setPersistenceRequired();
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        // The goal self-gates on the patrulier role; desk roles never run it.
        this.goalSelector.addGoal(0, new PatrolDutyGoal(this));
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        // The jailer role has its own damage rules handled by the civic layer;
        // generic NPCs are protected unless the service allows the damage.
        if (NpcInteractionService.jailerMayTakeDamage(this, source)) return false;
        return super.isInvulnerableTo(source);
    }

    @Override
    public boolean isInvulnerable() {
        // Officer roles must be damageable for the assault lifecycle
        // (damage/death events → institutional assault records); every desk
        // role stays immune.
        return !(NpcRoles.JAILER.equals(getRoleId())
                || NpcRoles.PATRULIER.equals(getRoleId()));
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level() instanceof ServerLevel serverLevel
                && NpcInteractionService.onNpcHurt(this, source, amount)) {
            return false;
        }
        return super.hurt(source, amount);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (level() instanceof ServerLevel serverLevel) {
            NpcInteractionService.interact(this, player, serverLevel, hand);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.SUCCESS;
    }

    /** DROP-1: officer roles are the institution's soldiers — killing one pays. */
    private boolean isSoldierRole() {
        return NpcRoles.PATRULIER.equals(getRoleId()) || NpcRoles.JAILER.equals(getRoleId());
    }

    /** The brass denomination item id — keyed by the tier ratio, never ordinal. */
    private static String brassCoinItemId(com.dwurdy.straja.domain.model.StrajaPolicies p) {
        String id = p.coinItemIds.get(p.coinTierRatio);
        if (id != null) return id;
        var tiers = new java.util.ArrayList<>(p.coinItemIds.keySet());
        java.util.Collections.sort(tiers);
        return tiers.isEmpty() ? null
                : p.coinItemIds.get(tiers.get(Math.min(1, tiers.size() - 1)));
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        if (!isSoldierRole()) return;
        // The officer's pay goes to whoever actually fought it — a soldier
        // dying to lava or a zombie pays the institution nothing.
        if (!recentlyHit) return;
        var runtime = com.dwurdy.straja.bootstrap.StrajaRuntime.get();
        if (runtime == null) return;
        var policies = runtime.context().policies();
        String brass = brassCoinItemId(policies);
        if (brass == null) return;
        var id = net.minecraft.resources.ResourceLocation.tryParse(brass);
        if (id == null) return;
        var item = net.minecraft.core.registries.BuiltInRegistries.ITEM
                .getOptional(id).orElse(null);
        if (item == null) return;
        int min = Math.max(0, policies.npcSoldierCoinsMin);
        int max = Math.max(min, policies.npcSoldierCoinsMax);
        int count = min + (max > min ? this.random.nextInt(max - min + 1) : 0);
        if (count > 0) this.spawnAtLocation(new net.minecraft.world.item.ItemStack(item, count));
        int xp = Math.max(0, policies.npcSoldierXp);
        if (xp > 0) {
            level.addFreshEntity(new net.minecraft.world.entity.ExperienceOrb(
                    level, getX(), getY() + 0.5, getZ(), xp));
        }
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public void remove(RemovalReason reason) {
        // A dead or despawned officer releases its beat state — engagement,
        // cooldown and any held prisoner — so the service never leaks it.
        if (reason != RemovalReason.UNLOADED_TO_CHUNK
                && reason != RemovalReason.UNLOADED_WITH_PLAYER) {
            var runtime = com.dwurdy.straja.bootstrap.StrajaRuntime.get();
            if (runtime != null) runtime.patrols().release(getStringUUID());
        }
        super.remove(reason);
    }

    // ---- registration ----

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, StrajaMod.MOD_ID);

    public static final Supplier<EntityType<StrajaNpcEntity>> NPC = ENTITY_TYPES.register(
            TYPE_NAME,
            () -> EntityType.Builder.of(StrajaNpcEntity::new, MobCategory.MISC)
                    .sized(0.6f, 1.95f)
                    .build(TYPE_NAME));

    public static void register(IEventBus bus) {
        ENTITY_TYPES.register(bus);
        bus.addListener(net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent.class,
                event -> event.put(NPC.get(), StrajaNpcEntity.createAttributes().build()));
    }
}
