package com.dwurdy.straja.gametest;

import com.dwurdy.straja.adapter.in.event.StrajaEvents;
import com.dwurdy.straja.adapter.in.npc.NpcInteractionService;
import com.dwurdy.straja.adapter.in.npc.NpcRoles;
import com.dwurdy.straja.adapter.in.npc.StrajaNpcEntity;
import com.dwurdy.straja.adapter.in.npc.PatrolOfficerFacade;
import com.dwurdy.straja.adapter.in.test.VirtualPlayerGateway;
import com.dwurdy.straja.adapter.out.minecraft.MinecraftPlayerGateway;
import com.dwurdy.straja.adapter.out.minecraft.WhipItem;
import com.dwurdy.straja.adapter.out.persistence.StrajaDataProvider;
import com.dwurdy.straja.application.service.NpcAdminService;
import com.dwurdy.straja.bootstrap.StrajaItems;
import com.dwurdy.straja.bootstrap.StrajaMenus;
import com.dwurdy.straja.bootstrap.StrajaRuntime;
import com.dwurdy.straja.domain.model.Cell;
import com.dwurdy.straja.domain.model.ItemSpec;
import com.dwurdy.straja.domain.model.NpcRegistry;
import com.dwurdy.straja.domain.model.PrisonStore;
import com.dwurdy.straja.domain.model.BoloStatus;
import com.dwurdy.straja.domain.model.Rank;
import com.dwurdy.straja.domain.model.SetupData;
import com.google.gson.GsonBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Blocking GameTests run by {@code runGameTestServer} on a real NeoForge
 * dedicated server. They exercise the live composition root
 * ({@link StrajaRuntime}) and the registered {@link StrajaEvents} listeners —
 * not mocks of them — so a regression at the event boundary fails the build.
 *
 * <p>All tests share one generated air-only structure ({@code straja:empty});
 * none of them assert on terrain, so geometry stays code-defined.
 */
@GameTestHolder("straja")
@PrefixGameTestTemplate(false)
public final class StrajaGameTests {
    private StrajaGameTests() {}

    private static StrajaRuntime runtime(GameTestHelper helper) {
        var runtime = StrajaRuntime.get();
        helper.assertTrue(runtime != null, "StrajaRuntime is not initialised on the game-test server");
        return runtime;
    }

    /**
     * The test commissioner holds the personnel appointment — the same
     * in-world selection {@code /straja setup commissioner} performs. No
     * identity ships as a config default, so fixtures grant the mandate.
     */
    private static VirtualPlayerGateway appointCommissioner(StrajaRuntime runtime) {
        var commissioner = new VirtualPlayerGateway("gt_commissioner");
        commissioner.setOp(true); // the cold-start op path /straja setup commissioner allows
        runtime.guards().setupCommissioner(commissioner, commissioner.uuid().toString());
        return commissioner;
    }

    private static ResourceLocation straja(String path) {
        return ResourceLocation.fromNamespaceAndPath("straja", path);
    }

    private static MinecraftPlayerGateway gateway(net.minecraft.server.level.ServerPlayer player) {
        return new MinecraftPlayerGateway(player.getServer(), player.getUUID());
    }

    /**
     * {@code makeMockPlayer} only produces a detached {@code Player}; the
     * event paths under test need a {@code ServerPlayer} registered in the
     * server player list, which this deprecated helper still provides. Single
     * call site keeps the future migration contained.
     */
    @SuppressWarnings("removal")
    private static net.minecraft.server.level.ServerPlayer mockPlayer(GameTestHelper helper) {
        return helper.makeMockServerPlayerInLevel();
    }

    /** Deferred registries actually populated on a booted server. */
    @GameTest(template = "empty")
    public static void registrationsPresent(GameTestHelper helper) {
        runtime(helper);
        for (String id : List.of("order_book", "mission_carnet", "archive_folder",
                "archive_document", "carbon_paper", "archive_stamp", "official_envelope",
                "room_marker", "prison_marker", "npc_wand", "patrol_wand", "survey_rod",
                "npc_cloner", "cuffs", "cuff_key", "bolt_cutters", "crowbar", "rope",
                "head_sack", "baton", "whip", "keychain", "fine_book", "fine_notice",
                "training_manual", "identity_card", "seal_stamp",
                "sealed_military_crate")) {
            helper.assertTrue(BuiltInRegistries.ITEM.get(straja(id)) != Items.AIR,
                    "missing item registration straja:" + id);
        }
        helper.assertTrue(BuiltInRegistries.ENTITY_TYPE.get(straja("straja_npc"))
                        == StrajaNpcEntity.NPC.get(),
                "missing entity registration straja:straja_npc");
        helper.assertTrue(BuiltInRegistries.MENU.get(straja("form")) == StrajaMenus.FORM.get(),
                "missing menu registration straja:form");
        helper.succeed();
    }

    /** Only people knock players out, /kill always kills, and nobody stays unkillable. */
    @GameTest(template = "empty")
    public static void deathWorksAgainAfterDyingDowned(GameTestHelper helper) {
        var runtime = runtime(helper);
        var attacker = mockPlayer(helper);
        var target = mockPlayer(helper);
        var sources = target.damageSources();

        helper.assertFalse(lethalHit(target, sources.lava()).isCanceled(),
                "lava must kill a healthy player as usual");
        helper.assertTrue(lethalHit(target, sources.playerAttack(attacker)).isCanceled(),
                "a player's lethal hit must knock out instead");
        helper.assertTrue(runtime.custodyRoleplay().isDowned(gateway(target)),
                "the target must be downed");
        helper.assertFalse(lethalHit(target, sources.genericKill()).isCanceled(),
                "/kill must work on a downed player");

        runtime.custodyRoleplay().recoverAfterDeath(gateway(target));
        target.setHealth(target.getMaxHealth());
        NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.entity.player.PlayerEvent
                .PlayerRespawnEvent(target, false));
        helper.assertFalse(lethalHit(target, sources.lava()).isCanceled(),
                "a respawned player must be able to die again");
        helper.assertTrue(lethalHit(target, sources.playerAttack(attacker)).isCanceled(),
                "a respawned player must be knocked out like anyone else");
        runtime.custodyRoleplay().recoverAfterDeath(gateway(target));
        helper.succeed();
    }

    private static LivingIncomingDamageEvent lethalHit(
            net.minecraft.server.level.ServerPlayer target,
            net.minecraft.world.damagesource.DamageSource source) {
        var event = new LivingIncomingDamageEvent(target, new DamageContainer(source, 200.0f));
        NeoForge.EVENT_BUS.post(event);
        return event;
    }

    /** The whip uses the same guarded, non-lethal custody pipeline as the baton. */
    @GameTest(template = "empty")
    public static void whipDamageRouting(GameTestHelper helper) {
        var runtime = runtime(helper);
        var attacker = mockPlayer(helper);
        var target = mockPlayer(helper);
        attacker.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(StrajaItems.WHIP.get()));

        var denied = new LivingIncomingDamageEvent(target,
                new DamageContainer(target.damageSources().playerAttack(attacker), 4.0f));
        NeoForge.EVENT_BUS.post(denied);
        helper.assertTrue(denied.isCanceled(), "a whip strike by a non-guard must be canceled");

        var attackerState = runtime.players().state(attacker.getUUID());
        attackerState.rank = Rank.GUARD.level();
        runtime.players().save(attacker.getUUID(), attackerState);
        target.setHealth(10.0f);
        target.setPos(attacker.getX() + 2, attacker.getY(), attacker.getZ());
        var capped = new LivingIncomingDamageEvent(target,
                new DamageContainer(target.damageSources().playerAttack(attacker), 4.0f));
        NeoForge.EVENT_BUS.post(capped);
        helper.assertFalse(capped.isCanceled(), "a guard's non-lethal whip strike must pass through");
        helper.assertTrue(capped.getAmount() == WhipItem.maxDamage(),
                "a whip strike must keep its low damage profile");
        helper.assertTrue(runtime.policies().whipKnockback > runtime.policies().whipDamage,
                "a whip must have more knockback than damage");
        helper.assertTrue(WhipItem.ATTACK_SPEED_BONUS > 0.0D,
                "a whip must provide faster follow-up attacks");
        var velocity = target.getDeltaMovement();
        helper.assertTrue(velocity.x * velocity.x + velocity.z * velocity.z > 0.1D,
                "a successful whip strike must apply visible knockback");
        helper.assertTrue(velocity.x > 0.1D, "the whip must push the target away from the attacker");

        target.setHealth(2.0f);
        var lethal = new LivingIncomingDamageEvent(target,
                new DamageContainer(target.damageSources().playerAttack(attacker), 4.0f));
        NeoForge.EVENT_BUS.post(lethal);
        helper.assertTrue(lethal.isCanceled(), "a lethal whip strike must be canceled");
        helper.assertTrue(runtime.custodyRoleplay().isDowned(gateway(target)),
                "a lethal whip strike must down the target");
        helper.assertTrue(target.getHealth() == 1.0f,
                "a whip knockout must leave the target at 1 health");
        runtime.custodyRoleplay().recoverAfterDeath(gateway(target));
        helper.succeed();
    }

    /** Spawn, registry adoption, reload and fail-closed unknown roles. */
    @GameTest(template = "empty")
    public static void npcRegistryLifecycle(GameTestHelper helper) {
        var runtime = runtime(helper);
        ServerLevel level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));

        // A known-role NPC self-registers through the join hook on spawn.
        var npc = StrajaNpcEntity.spawn(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5,
                "receptionist", "skin_a", "Reception");
        helper.assertTrue(npc.isAlive() && level.getEntity(npc.getUUID()) == npc,
                "spawned NPC must be tracked by the level");
        var registration = runtime.npcRegistry().registration(npc.getStringUUID());
        helper.assertTrue(registration != null && "receptionist".equals(registration.role()),
                "the join hook must adopt a spawned NPC into the registry");

        // Re-adoption is idempotent and never overwrites the persisted role.
        runtime.npcRegistry().adopt(npc.getStringUUID(), "jailer");
        registration = runtime.npcRegistry().registration(npc.getStringUUID());
        helper.assertTrue(registration != null && "receptionist".equals(registration.role()),
                "adopt must be idempotent for an already-registered entity");

        // Unknown roles fail closed: nothing reaches the registry.
        var bogus = StrajaNpcEntity.spawn(level, pos.getX() + 2.5, pos.getY(), pos.getZ() + 0.5,
                "not_a_role", null, null);
        helper.assertTrue(runtime.npcRegistry().registration(bogus.getStringUUID()) == null,
                "an unknown role must not be registered");

        // Role and skin survive an NBT round trip — the reload path.
        var tag = npc.saveWithoutId(new CompoundTag());
        var reloaded = StrajaNpcEntity.NPC.get().create(level);
        reloaded.load(tag);
        helper.assertTrue("receptionist".equals(reloaded.getRoleId()),
                "a reloaded NPC must keep its role");
        helper.assertTrue("skin_a".equals(reloaded.getSkin()),
                "a reloaded NPC must keep its skin");
        helper.succeed();
    }

    /**
     * INST-4 live smoke: a bound patrulier restrains a wanted player inside
     * cuff range and books them into the nearest free station cell — the
     * full spawn→engage→cuff→book loop with zero humans on duty.
     */
    @GameTest(template = "empty")
    public static void patrolOfficerCuffsAndBooksWanted(GameTestHelper helper) {
        var runtime = runtime(helper);
        ServerLevel level = helper.getLevel();
        var post = helper.absolutePos(new BlockPos(1, 1, 1));
        var npc = StrajaNpcEntity.spawn(level, post.getX() + 0.5, post.getY(),
                post.getZ() + 0.5, NpcRoles.PATRULIER, null, null);
        runtime.npcs().register(npc.getStringUUID(), NpcRoles.PATRULIER);
        helper.assertTrue(npc.hasPost(),
                "the patrol officer must bind its spawn point as the post");
        helper.assertTrue(!npc.isNoAi(),
                "the patrol officer must have AI enabled to enforce the law");
        var suspect = mockPlayer(helper);
        suspect.setPos(post.getX() + 1.5, post.getY(), post.getZ() + 0.5);
        runtime.bolos().flagSystem(suspect.getStringUUID(),
                suspect.getName().getString(), "fugar");
        // A free station cell in the suspect's dimension.
        var data = runtime.context().prison().read();
        var cell = new Cell();
        cell.id = "patrol_cell";
        cell.dimension = level.dimension().location().toString();
        cell.minX = post.getX() - 2;
        cell.maxX = post.getX() + 2;
        cell.minY = post.getY() - 2;
        cell.maxY = post.getY() + 4;
        cell.minZ = post.getZ() + 8;
        cell.maxZ = post.getZ() + 12;
        data.cells.removeIf(c -> cell.id.equalsIgnoreCase(c.id));
        data.cells.add(cell);
        runtime.context().prison().write(data);
        // The officer stands at the suspect's shoulder — inside cuff range.
        npc.setPos(suspect.getX() - 1.0, suspect.getY(), suspect.getZ());
        runtime.patrols().tick(new PatrolOfficerFacade(npc, level));
        helper.assertTrue(runtime.context().custody().read().cuffed
                        .containsKey(suspect.getStringUUID()),
                "the patrol officer must restrain a wanted suspect in cuff range");
        var booked = runtime.context().prison().read().sentences.stream()
                .anyMatch(s -> suspect.getStringUUID().equals(s.targetUuid));
        helper.assertTrue(booked, "the suspect must be booked into a cell");
        // And an innocent bystander is never touched.
        var bystander = mockPlayer(helper);
        bystander.setPos(post.getX() + 1.5, post.getY(), post.getZ() + 0.5);
        runtime.patrols().tick(new PatrolOfficerFacade(npc, level));
        helper.assertFalse(runtime.context().custody().read().cuffed
                        .containsKey(bystander.getStringUUID()),
                "an innocent must never be restrained");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void surrenderBooksViolentOffender(GameTestHelper helper) {
        var runtime = runtime(helper);
        ServerLevel level = helper.getLevel();
        var suspect = mockPlayer(helper);
        var post = helper.absolutePos(new BlockPos(1, 1, 1));
        suspect.setPos(post.getX() + 0.5, post.getY(), post.getZ() + 0.5);
        runtime.bolos().flagSystem(suspect.getStringUUID(),
                suspect.getName().getString(), "fugar");
        var data = runtime.context().prison().read();
        var cell = new Cell();
        cell.id = "surrender_cell";
        cell.dimension = level.dimension().location().toString();
        cell.minX = post.getX() - 2;
        cell.maxX = post.getX() + 2;
        cell.minY = post.getY() - 2;
        cell.maxY = post.getY() + 4;
        cell.minZ = post.getZ() + 8;
        cell.maxZ = post.getZ() + 12;
        data.cells.removeIf(c -> cell.id.equalsIgnoreCase(c.id));
        data.cells.add(cell);
        runtime.context().prison().write(data);
        helper.assertTrue(runtime.surrenders().surrender(gateway(suspect)),
                "a wanted player must be able to turn themselves in");
        var booked = runtime.context().prison().read().sentences.stream()
                .filter(s -> suspect.getStringUUID().equals(s.targetUuid))
                .findFirst().orElse(null);
        helper.assertTrue(booked != null, "the surrender must produce a sentence");
        helper.assertFalse(booked.cellId.isBlank(),
                "a free cell must be claimed, not waitlisted");
        int expectedDays = Math.max(1,
                runtime.context().policies().prisonDefaultSentenceDays * 75 / 100);
        helper.assertTrue(booked.sentenceDays == expectedDays,
                "voluntary clemency prices " + expectedDays + " days, got "
                        + booked.sentenceDays);
        helper.assertFalse(runtime.wantedRoleplay().isWanted(suspect.getUUID()),
                "the wanted mark must resolve on booking");
        helper.assertTrue(runtime.context().custody().read().cuffed
                        .containsKey(suspect.getStringUUID()),
                "restraints ride the sentence — releaseFromJail cleans them");
        helper.succeed();
    }

    /** COR-1 smoke: a pocketed bribe leaves a trail; a citizen report turns it into a warrant. */
    @GameTest(template = "empty")
    public static void denuntFindsTheMoneyTrail(GameTestHelper helper) {
        var runtime = runtime(helper);
        var reporter = mockPlayer(helper);
        var guard = mockPlayer(helper);
        var payer = mockPlayer(helper);
        var state = runtime.players().state(guard.getUUID());
        state.rank = Rank.GUARD.level();
        state.duty = true;
        runtime.players().save(guard.getUUID(), state);
        runtime.corruptions().recordBribe(gateway(guard), gateway(payer), 120, false);
        helper.assertTrue(runtime.corruptions().denunt(gateway(reporter),
                        guard.getStringUUID()),
                "a citizen report must run");
        helper.assertTrue(runtime.context().bolos().read().records.stream().anyMatch(
                        r -> guard.getStringUUID().equals(r.subjectUuid)
                                && r.status == BoloStatus.ACTIVE),
                "the money trail must write the warrant");
        helper.succeed();
    }

    /** ITEM-1: report against a registered officer with no native entity relieves it — no BOLO a patrol could never serve. */
    @GameTest(template = "empty")
    public static void denuntDismissesRegisteredNpc(GameTestHelper helper) {
        var runtime = runtime(helper);
        var reporter = mockPlayer(helper);
        var payer = mockPlayer(helper);
        String npcUuid = java.util.UUID.randomUUID().toString();
        runtime.npcs().register(npcUuid, NpcRoles.PATRULIER);
        runtime.corruptions().recordBribe(npcUuid, "Bound Officer",
                gateway(payer), 120, false);
        helper.assertTrue(runtime.corruptions().denunt(gateway(reporter), npcUuid),
                "a citizen report must run");
        helper.assertTrue(runtime.npcs().registration(npcUuid) == null,
                "the convicted officer must lose the badge");
        helper.assertTrue(runtime.context().bolos().read().records.stream()
                        .noneMatch(r -> npcUuid.equals(r.subjectUuid)),
                "an NPC never carries a player warrant");
        helper.succeed();
    }

    /** DROP-1 smoke: a fallen officer pays its own bounty — brass coins and experience. */
    @GameTest(template = "empty")
    public static void soldierDropsCoinsAndXp(GameTestHelper helper) {
        var level = helper.getLevel();
        long chunk = new net.minecraft.world.level.ChunkPos(helper.absolutePos(new BlockPos(1, 1, 1))).toLong();
        // The drops exist but no search finds them until the chunk's entities have loaded.
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(level.areEntitiesLoaded(chunk),
                        "the chunk's entities must load"))
                .thenExecute(() -> soldierDropsCoinsAndXpWithTestCoin(helper))
                .thenSucceed();
    }

    private static void soldierDropsCoinsAndXpWithTestCoin(GameTestHelper helper) {
        var runtime = runtime(helper);
        var policies = runtime.context().policies();
        // The pack's currency comes from adys_decorations, which the bare
        // gametest env cannot load — pin the brass tier to a vanilla item so
        // the drop contract is exercised in any world.
        int brassKey = policies.coinTierRatio;
        String originalCoin = policies.coinItemIds.put(brassKey, "minecraft:emerald");
        try {
            soldierDropsCoinsAndXpBody(helper, runtime, policies);
        } finally {
            if (originalCoin == null) policies.coinItemIds.remove(brassKey);
            else policies.coinItemIds.put(brassKey, originalCoin);
        }
    }

    private static void soldierDropsCoinsAndXpBody(GameTestHelper helper,
            com.dwurdy.straja.bootstrap.StrajaRuntime runtime,
            com.dwurdy.straja.domain.model.StrajaPolicies policies) {
        ServerLevel level = helper.getLevel();
        var post = helper.absolutePos(new BlockPos(1, 1, 1));
        var npc = StrajaNpcEntity.spawn(level, post.getX() + 0.5, post.getY(),
                post.getZ() + 0.5, NpcRoles.PATRULIER, null, null);
        runtime.npcs().register(npc.getStringUUID(), NpcRoles.PATRULIER);
        var killer = mockPlayer(helper);
        killer.setPos(npc.getX() + 1.0, npc.getY(), npc.getZ());
        npc.hurt(level.damageSources().playerAttack(killer), 500.0f);
        helper.assertTrue(!npc.isAlive(), "the officer must die to the attack");
        var area = net.minecraft.world.phys.AABB.ofSize(
                net.minecraft.world.phys.Vec3.atCenterOf(post), 6, 4, 6);
        String brass = policies.coinItemIds.get(policies.coinTierRatio);
        helper.assertTrue(brass != null, "the brass tier must resolve");
        boolean coins = level.getEntitiesOfClass(
                        net.minecraft.world.entity.item.ItemEntity.class, area)
                .stream().anyMatch(ie -> {
                    String id = net.minecraft.core.registries.BuiltInRegistries.ITEM
                            .getKey(ie.getItem().getItem()).toString();
                    return brass.equals(id)
                            && ie.getItem().getCount()
                                    >= runtime.context().policies().npcSoldierCoinsMin;
                });
        helper.assertTrue(coins, "the fallen officer must drop brass coins");
        boolean orb = !level.getEntitiesOfClass(
                net.minecraft.world.entity.ExperienceOrb.class, area).isEmpty();
        helper.assertTrue(orb, "the fallen officer must drop experience");
    }

    /** Damage-boundary semantics: deny unauthorized, cap non-lethal, down on lethal, pass vanilla hits. */
    @GameTest(template = "empty")
    public static void batonDamageRouting(GameTestHelper helper) {
        var runtime = runtime(helper);
        var attacker = mockPlayer(helper);
        var target = mockPlayer(helper);

        // An unauthorized holder never reaches the damage pipeline.
        attacker.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(StrajaItems.BATON.get()));
        var denied = new LivingIncomingDamageEvent(target,
                new DamageContainer(target.damageSources().playerAttack(attacker), 4.0f));
        NeoForge.EVENT_BUS.post(denied);
        helper.assertTrue(denied.isCanceled(),
                "a baton strike by a non-guard must be canceled");

        // An enforcement-capable guard's non-lethal strike is capped so a
        // baton alone can never drop the target below 1 health.
        var attackerState = runtime.players().state(attacker.getUUID());
        attackerState.rank = Rank.GUARD.level();
        runtime.players().save(attacker.getUUID(), attackerState);
        var capped = new LivingIncomingDamageEvent(target,
                new DamageContainer(target.damageSources().playerAttack(attacker), 4.0f));
        NeoForge.EVENT_BUS.post(capped);
        helper.assertFalse(capped.isCanceled(), "a guard's non-lethal baton strike must pass through");
        helper.assertTrue(capped.getAmount()
                        == (float) runtime.custodyRoleplay().capBatonDamage(
                                target.getHealth(), target.getAbsorptionAmount()),
                "baton damage must be rewritten to the non-lethal cap");

        // A lethal baton strike becomes a knockout, not a death.
        target.setHealth(2.0f);
        var lethal = new LivingIncomingDamageEvent(target,
                new DamageContainer(target.damageSources().playerAttack(attacker), 4.0f));
        NeoForge.EVENT_BUS.post(lethal);
        helper.assertTrue(lethal.isCanceled(), "a lethal baton strike must be canceled");
        helper.assertTrue(runtime.custodyRoleplay().isDowned(gateway(target)),
                "a lethal baton strike must down the target");
        helper.assertTrue(target.getHealth() == 1.0f,
                "a downed target must be left at 1 health");

        // An ordinary unarmed hit is untouched by the custody pipeline.
        var bystander = mockPlayer(helper);
        attacker.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        var plain = new LivingIncomingDamageEvent(bystander,
                new DamageContainer(bystander.damageSources().playerAttack(attacker), 4.0f));
        NeoForge.EVENT_BUS.post(plain);
        helper.assertFalse(plain.isCanceled(), "ordinary non-lethal damage must reach vanilla");
        helper.assertTrue(plain.getAmount() == 4.0f, "ordinary damage must not be modified");
        runtime.custodyRoleplay().recoverAfterDeath(gateway(target));
        helper.succeed();
    }

    /** The per-hand interact packets must dispatch once, and the trailing
     *  item-use packet must not fire the air gesture inside the dedup window. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void interactPacketDedup(GameTestHelper helper) {
        var runtime = runtime(helper);
        ServerLevel level = helper.getLevel();
        var player = mockPlayer(helper);
        // The cloner only fires for a tool holder — an op covers the check.
        player.getServer().getPlayerList().op(player.getGameProfile());
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(StrajaItems.NPC_CLONER.get()));
        var gateway = gateway(player);
        String dimension = level.dimension().location().toString();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var npc = StrajaNpcEntity.spawn(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5,
                "archivist", null, "Archivist");

        // The offhand follow-up packet is claimed but must not dispatch twice.
        var offhand = new PlayerInteractEvent.EntityInteract(player, InteractionHand.OFF_HAND, npc);
        NeoForge.EVENT_BUS.post(offhand);
        helper.assertTrue(offhand.isCanceled(), "the offhand interact packet must be claimed");
        helper.assertTrue(runtime.adminTools()
                        .cloneSpawnAt(gateway, dimension, pos.getX(), pos.getY(), pos.getZ()) == null,
                "the offhand packet must not capture a template");

        // The main-hand packet performs the capture, exactly once.
        var mainHand = new PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND, npc);
        NeoForge.EVENT_BUS.post(mainHand);
        helper.assertTrue(mainHand.isCanceled(), "the main-hand interact packet must be claimed");
        helper.assertTrue(runtime.adminTools()
                        .cloneSpawnAt(gateway, dimension, pos.getX(), pos.getY(), pos.getZ()) != null,
                "the main-hand packet must capture the NPC template");

        // The item-use packet trailing the interact is suppressed inside the
        // dedup window, so it cannot fire the sneak-clear air gesture.
        player.setShiftKeyDown(true);
        var trailing = new PlayerInteractEvent.RightClickItem(player, InteractionHand.MAIN_HAND);
        NeoForge.EVENT_BUS.post(trailing);
        helper.assertFalse(trailing.isCanceled(),
                "the trailing item-use packet must be suppressed");
        helper.assertTrue(runtime.adminTools()
                        .cloneSpawnAt(gateway, dimension, pos.getX(), pos.getY(), pos.getZ()) != null,
                "the suppressed packet must not clear the captured template");

        // Outside the window the same gesture performs the clear.
        helper.runAfterDelay(3, () -> {
            var late = new PlayerInteractEvent.RightClickItem(player, InteractionHand.MAIN_HAND);
            NeoForge.EVENT_BUS.post(late);
            helper.assertTrue(late.isCanceled(),
                    "a sneak use outside the dedup window must clear the template");
            helper.assertTrue(runtime.adminTools()
                            .cloneSpawnAt(gateway, dimension, pos.getX(), pos.getY(), pos.getZ()) == null,
                    "the captured template must be cleared");
            helper.succeed();
        });
    }

    /**
     * rc.4 regression (report-form journey): a held bookshelf book earns its
     * Secretary copy, but the copy is an affordance, not a gate — the
     * desk/chat surface must still dispatch so common institution tasks stay
     * reachable through the GUI instead of an item-only flow. A mock player's
     * connection cannot carry the advanced-open payload, so the surface
     * resolves through the chat fallback here: dispatched surfaces mint one
     * action token per row, which is the observable contract.
     */
    @GameTest(template = "empty")
    public static void secretaryBookCopyKeepsSurfaceReachable(GameTestHelper helper) {
        var runtime = runtime(helper);
        ServerLevel level = helper.getLevel();
        var player = mockPlayer(helper);
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        // Keep the assertion about the fix, not the environment's flag state.
        boolean menusBefore = com.dwurdy.straja.config.StrajaServerConfig.NPC_MENUS_ENABLED
                .getAsBoolean();
        com.dwurdy.straja.config.StrajaServerConfig.NPC_MENUS_ENABLED.set(true);
        try {
            // Unregistered native entity — the mobInteract leg.
            var npc = StrajaNpcEntity.spawn(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5,
                    "secretary", null, "Secretary");
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.WRITTEN_BOOK));
            NpcInteractionService.interact(npc, player, level,
                    InteractionHand.MAIN_HAND);
            helper.assertTrue(countItems(player, Items.WRITTEN_BOOK) == 2,
                    "the held book must still produce a Secretary copy");
            helper.assertTrue(NpcInteractionService.pendingActionsFor(player.getUUID()) > 0,
                    "the NPC surface must still dispatch while the player holds a book (mobInteract leg)");

            // Registry-bound entity — the EntityInteract leg real clients take.
            runtime.npcRegistry().adopt(npc.getStringUUID(), "secretary");
            long issued = NpcInteractionService.pendingActionsFor(player.getUUID());
            var interactEvent = new PlayerInteractEvent.EntityInteract(
                    player, InteractionHand.MAIN_HAND, npc);
            NeoForge.EVENT_BUS.post(interactEvent);
            helper.assertTrue(countItems(player, Items.WRITTEN_BOOK) == 3,
                    "the registry-bound interact must still copy the held book");
            helper.assertTrue(NpcInteractionService.pendingActionsFor(player.getUUID()) > issued,
                    "the NPC surface must still dispatch while the player holds a book (event leg)");
            npc.discard();
        } finally {
            com.dwurdy.straja.config.StrajaServerConfig.NPC_MENUS_ENABLED.set(menusBefore);
        }
        helper.succeed();
    }

    private static int countItems(net.minecraft.server.level.ServerPlayer player,
                                  net.minecraft.world.item.Item item) {
        int count = 0;
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            count += inventory.getItem(slot).is(item)
                    ? inventory.getItem(slot).getCount() : 0;
        }
        return count;
    }

    /**
     * rc.4 regression (physical-items journey): reset-all must leave real
     * players inventory-empty as well — an arrest's proces-verbal used to
     * survive into the next scenario's held slot and block the give check.
     * The command also wipes every Straja store, so the test has a batch of its
     * own: beside others it removed their cuffs, cells and sentences mid-test.
     */
    @GameTest(template = "empty", batch = "resetAll")
    public static void resetAllClearsOnlineInventories(GameTestHelper helper) {
        var runtime = runtime(helper);
        var server = helper.getLevel().getServer();
        var dispatcher = server.getCommands().getDispatcher();
        List<String> lines = new ArrayList<>();
        var admin = capturingSource(helper, lines);
        var player = mockPlayer(helper);
        player.getInventory().setItem(0, new ItemStack(Items.WRITTEN_BOOK));

        var snapshots = new java.util.HashMap<net.minecraft.server.level.ServerPlayer,
                java.util.List<net.minecraft.core.NonNullList<ItemStack>>>();
        for (var other : server.getPlayerList().getPlayers()) {
            if (other == player) continue;
            var inv = other.getInventory();
            var compartments = new ArrayList<net.minecraft.core.NonNullList<ItemStack>>();
            for (var compartment : java.util.List.of(inv.items, inv.armor, inv.offhand)) {
                var copy = net.minecraft.core.NonNullList.withSize(
                        compartment.size(), ItemStack.EMPTY);
                for (int i = 0; i < compartment.size(); i++) {
                    copy.set(i, compartment.get(i).copy());
                }
                compartments.add(copy);
            }
            snapshots.put(other, compartments);
        }
        var testStoreBefore = runtime.context().test().read();

        boolean previous = runtime.policies().testCommandsEnabled;
        runtime.policies().testCommandsEnabled = true;
        try {
            run(helper, dispatcher, admin, "straja test reset-all");
            helper.assertTrue(player.getInventory().isEmpty(),
                    "reset-all must clear online player inventories");
            for (var other : snapshots.keySet()) {
                helper.assertTrue(other.getInventory().isEmpty(),
                        "reset-all must clear every online player's inventory");
            }
        } finally {
            runtime.policies().testCommandsEnabled = previous;
            runtime.context().test().write(testStoreBefore);
            snapshots.forEach((other, compartments) -> {
                var inv = other.getInventory();
                var targets = java.util.List.of(inv.items, inv.armor, inv.offhand);
                for (int c = 0; c < compartments.size(); c++) {
                    var source = compartments.get(c);
                    var target = targets.get(c);
                    for (int i = 0; i < source.size(); i++) {
                        target.set(i, source.get(i));
                    }
                }
            });
        }
        helper.succeed();
    }

    /** A confirmed cell protects its blocks from non-admin players only. */
    @GameTest(template = "empty")
    public static void cellProtection(GameTestHelper helper) {
        var runtime = runtime(helper);
        ServerLevel level = helper.getLevel();
        String dimension = level.dimension().location().toString();

        // A cell needs a sealed shell: the selected interior plus a one-block
        // solid surround with exactly one two-block door on the boundary.
        for (int x = 0; x <= 4; x++) {
            for (int y = 0; y <= 4; y++) {
                for (int z = 0; z <= 4; z++) {
                    boolean shell = x == 0 || x == 4 || y == 0 || y == 4 || z == 0 || z == 4;
                    if (!shell || (z == 0 && x == 2 && (y == 1 || y == 2))) continue;
                    helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
                }
            }
        }
        helper.setBlock(new BlockPos(2, 1, 0), Blocks.OAK_DOOR.defaultBlockState()
                .setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        helper.setBlock(new BlockPos(2, 2, 0), Blocks.OAK_DOOR.defaultBlockState()
                .setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));

        var commissioner = appointCommissioner(runtime);
        commissioner.setDimension(dimension);
        var cornerA = helper.absolutePos(new BlockPos(1, 1, 1));
        var cornerB = helper.absolutePos(new BlockPos(3, 3, 3));
        helper.assertFalse(runtime.adminTools().cellClick(commissioner, dimension,
                        cornerA.getX(), cornerA.getY(), cornerA.getZ()),
                "the first corner click only starts the selection");
        helper.assertTrue(runtime.adminTools().cellClick(commissioner, dimension,
                        cornerB.getX(), cornerB.getY(), cornerB.getZ()),
                "the second corner click must complete the selection");
        runtime.adminTools().cellConfirm(commissioner);

        var inside = helper.absolutePos(new BlockPos(2, 2, 2));
        var outside = helper.absolutePos(new BlockPos(7, 2, 7));
        helper.assertTrue(runtime.prisonRoleplay().insideCell(dimension,
                        inside.getX(), inside.getY(), inside.getZ()),
                "the confirmed selection must register a cell");

        var intruder = mockPlayer(helper);
        var breakInside = new BlockEvent.BreakEvent(level, inside,
                level.getBlockState(inside), intruder);
        NeoForge.EVENT_BUS.post(breakInside);
        helper.assertTrue(breakInside.isCanceled(),
                "blocks inside a cell must resist non-admin changes");

        var breakOutside = new BlockEvent.BreakEvent(level, outside,
                level.getBlockState(outside), intruder);
        NeoForge.EVENT_BUS.post(breakOutside);
        helper.assertFalse(breakOutside.isCanceled(),
                "blocks outside protected areas must stay mutable");

        // The GameTest world persists across runs — the confirmed cell must
        // not leak into the shared cell pool or it eventually hits maxCells.
        var prison = runtime.context().prison().read();
        prison.cells.removeIf(c -> c != null && dimension.equals(c.dimension)
                && inside.getX() >= c.minX && inside.getX() <= c.maxX
                && inside.getY() >= c.minY && inside.getY() <= c.maxY
                && inside.getZ() >= c.minZ && inside.getZ() <= c.maxZ);
        runtime.context().prison().write(prison);
        helper.succeed();
    }

    /** Login/logout recovery is idempotent: re-running it must neither drop
     *  nor duplicate a restraint. */
    @GameTest(template = "empty")
    public static void recoveryIdempotent(GameTestHelper helper) {
        var runtime = runtime(helper);
        var commissioner = appointCommissioner(runtime);
        commissioner.giveVerified(ItemSpec.of("straja:rope", 1));
        commissioner.selectSlot(0);
        var victim = new VirtualPlayerGateway("victim");

        helper.assertTrue(runtime.custodyRoleplay().applyRope(commissioner, victim),
                "binding two online players must succeed");
        helper.assertTrue(runtime.custodyRoleplay().isBound(victim),
                "the victim must be bound after applyRope");

        // Re-applying hits the idempotent path instead of stacking a record.
        // The rope is consumed on success, so the issuer needs a fresh one.
        commissioner.clearLog();
        commissioner.giveVerified(ItemSpec.of("straja:rope", 1));
        commissioner.selectSlot(0);
        helper.assertTrue(runtime.custodyRoleplay().applyRope(commissioner, victim),
                "re-applying rope to a bound target stays a success");
        helper.assertTrue(commissioner.messageLog().stream().anyMatch(m -> m.contains("already bound")),
                "re-applying rope must hit the already-bound path");

        // Recovery may legitimately apply or clear restraint effects — the
        // idempotency invariant is a steady state: cycles 2+ must reproduce
        // cycle 1's effect set exactly.
        runtime.custodyRoleplay().recoverOnLogout(victim);
        runtime.custodyRoleplay().recoverOnLogin(victim);
        helper.assertTrue(runtime.custodyRoleplay().isBound(victim),
                "the restraint must survive the first recovery cycle");
        var steadyState = victim.effects().keySet();
        for (int i = 2; i <= 3; i++) {
            runtime.custodyRoleplay().recoverOnLogout(victim);
            runtime.custodyRoleplay().recoverOnLogin(victim);
            final int pass = i;
            helper.assertTrue(runtime.custodyRoleplay().isBound(victim),
                    "the restraint must survive recovery pass " + pass);
            helper.assertTrue(victim.effects().keySet().equals(steadyState),
                    "recovery pass " + pass + " must not stack or drop effects");
        }
        helper.succeed();
    }

    /** Paper-item metadata is untrusted input: forged ids fail closed while
     *  well-formed ones reach the owning service. */
    @GameTest(template = "empty")
    public static void physicalItemRouting(GameTestHelper helper) {
        var runtime = runtime(helper);

        var forged = new VirtualPlayerGateway("forged");
        forged.giveVerified(new ItemSpec("straja:archive_document", 1,
                Map.of("ArchiveDocumentId", "../../etc"), null));
        forged.selectSlot(0);
        helper.assertTrue(StrajaEvents.usePhysicalItem(runtime, forged),
                "a registered paper item must be routed");
        helper.assertTrue(forged.messageLog().stream().anyMatch(m -> m.contains("valid reference")),
                "forged document metadata must fail closed");

        var scholar = new VirtualPlayerGateway("scholar");
        scholar.giveVerified(new ItemSpec("straja:archive_document", 1,
                Map.of("ArchiveDocumentId", "missing_doc"), null));
        scholar.selectSlot(0);
        helper.assertTrue(StrajaEvents.usePhysicalItem(runtime, scholar),
                "a well-formed document id must be routed");
        helper.assertTrue(scholar.messageLog().stream().anyMatch(m -> m.contains("The sheet does not exist")),
                "the service must answer a well-formed unknown id");

        var civilian = new VirtualPlayerGateway("civilian");
        civilian.giveVerified(ItemSpec.of("minecraft:stone", 1));
        civilian.selectSlot(0);
        helper.assertFalse(StrajaEvents.usePhysicalItem(runtime, civilian),
                "non-paper items must not be claimed");
        helper.succeed();
    }

    /** Archive papers enter canonical bookshelves but never Secretary copy. */
    @GameTest(template = "empty")
    public static void archivePapersAreBookshelfCompatibleWithoutCopyLeak(GameTestHelper helper) {
        runtime(helper);
        var folder = new ItemStack(StrajaItems.ARCHIVE_FOLDER.get());
        var document = new ItemStack(StrajaItems.ARCHIVE_DOCUMENT.get());
        helper.assertTrue(folder.is(ItemTags.BOOKSHELF_BOOKS),
                "archive folders must be accepted by the canonical bookshelf tag");
        helper.assertTrue(document.is(ItemTags.BOOKSHELF_BOOKS),
                "archive documents must be accepted by the canonical bookshelf tag");

        var player = mockPlayer(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, folder);
        helper.assertTrue(gateway(player).copyMainHandBook()
                        == com.dwurdy.straja.application.port.out.PlayerGateway.BookCopyResult.NOT_A_BOOK,
                "Secretary must not duplicate archive folders through the generic bookshelf tag");
        helper.assertTrue(player.getInventory().countItem(StrajaItems.ARCHIVE_FOLDER.get()) == 1,
                "rejecting the copy must leave exactly the original folder");
        helper.succeed();
    }

    /** A real server-issued ID card is routed back to its UUID-bound record. */
    @GameTest(template = "empty")
    public static void identityCardIssueAndPhysicalRead(GameTestHelper helper) {
        var runtime = runtime(helper);
        var issuer = mockPlayer(helper);
        var holder = mockPlayer(helper);
        issuer.getServer().getPlayerList().op(issuer.getGameProfile());

        helper.assertTrue(runtime.identityCards().issue(gateway(issuer), gateway(holder)),
                "an operator must be able to issue a buletin to an online player");
        holder.getInventory().selected = 0;
        helper.assertTrue(holder.getInventory().countItem(StrajaItems.IDENTITY_CARD.get()) == 1,
                "issuing a buletin must deliver exactly one physical card");
        helper.assertTrue(StrajaEvents.usePhysicalItem(runtime, gateway(holder)),
                "the registered buletin item must be claimed by the physical-item router");
        helper.assertTrue(holder.getInventory().getItem(0).getOrDefault(
                net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                net.minecraft.network.chat.Component.empty()).getString().contains("Identity Card"),
                "the delivered item must carry a readable buletin name");
        helper.succeed();
    }

    /**
     * #201: bare /straja, /straja help and /straja ajutor are the player
     * recovery surface — they must parse and execute at permission 0 — while
     * subtree help and admin commands stay behind the parse-time gate.
     */
    @GameTest(template = "empty")
    public static void strajaHelpRunsAtPermissionZero(GameTestHelper helper) {
        runtime(helper);
        var dispatcher = helper.getLevel().getServer().getCommands().getDispatcher();
        var playerSource = mockPlayer(helper).createCommandSourceStack();
        helper.assertTrue(!playerSource.hasPermission(1),
                "the mock player must sit at permission 0 for this test");

        for (String command : List.of("straja", "straja help", "straja ajutor")) {
            try {
                helper.assertTrue(dispatcher.execute(command, playerSource) == 1,
                        "'" + command + "' must print the player orientation at permission 0");
            } catch (CommandSyntaxException e) {
                helper.fail("'" + command + "' must parse at permission 0: " + e.getMessage());
            }
        }

        for (String adminOnly : List.of("straja backup", "straja status help")) {
            boolean refused = false;
            try {
                dispatcher.execute(adminOnly, playerSource);
            } catch (CommandSyntaxException e) {
                refused = true;
            }
            helper.assertTrue(refused,
                    "'" + adminOnly + "' must stay unparsed at permission 0");
        }

        var adminSource = helper.getLevel().getServer().createCommandSourceStack();
        try {
            helper.assertTrue(dispatcher.execute("straja help", adminSource) == 1,
                    "/straja help must keep the admin index at operator level");
            helper.assertTrue(dispatcher.execute("straja", adminSource) == 1,
                    "bare /straja must resolve to the admin index at operator level");
        } catch (CommandSyntaxException e) {
            helper.fail("admin help must keep working: " + e.getMessage());
        }
        helper.succeed();
    }

    /**
     * #204 spot check on a real server: a civilian actor trying the member-only
     * duty action must receive a structured refusal — translatable
     * {@code straja.refusal.format} carrying a reason key and a
     * {@code straja.remedy.*} next step — and stay off duty.
     */
    @GameTest(template = "empty")
    public static void refusalCarriesReasonAndRemedy(GameTestHelper helper) {
        var runtime = runtime(helper);
        List<Component> captured = new ArrayList<>();
        CommandSource capture = new CommandSource() {
            @Override public void sendSystemMessage(Component component) {
                captured.add(component);
            }
            @Override public boolean acceptsSuccess() { return true; }
            @Override public boolean acceptsFailure() { return true; }
            @Override public boolean shouldInformAdmins() { return false; }
        };
        var source = new CommandSourceStack(capture, Vec3.ZERO, Vec2.ZERO,
                helper.getLevel(), 4, "gametest", Component.literal("gametest"),
                helper.getLevel().getServer(), null);
        var civilian = new com.dwurdy.straja.adapter.in.command.ConsolePlayerGateway(source);

        runtime.guardDuty().startDuty(civilian);

        Component refusal = captured.stream()
                .filter(c -> c.getContents() instanceof TranslatableContents t
                        && "straja.refusal.format".equals(t.getKey()))
                .findFirst().orElse(null);
        helper.assertTrue(refusal != null,
                "a denied member-only action must answer with the refusal format, got: "
                        + captured);
        var args = ((TranslatableContents) refusal.getContents()).getArgs();
        helper.assertTrue(args.length >= 2
                        && args[0] instanceof Component reason
                        && reason.getContents() instanceof TranslatableContents reasonT
                        && reasonT.getKey().startsWith("straja.")
                        && args[1] instanceof Component remedy
                        && remedy.getContents() instanceof TranslatableContents remedyT
                        && remedyT.getKey().startsWith("straja.remedy."),
                "the refusal must carry a reason key and a straja.remedy.* next step");
        helper.assertTrue(!runtime.playerQueries().isOnDutyGuard(civilian),
                "a refused duty start must leave the civilian off duty");
        helper.succeed();
    }

    /** Captures every chat line a command sends, so output text is assertable. */
    private static CommandSourceStack capturingSource(GameTestHelper helper, List<String> sink) {
        var server = helper.getLevel().getServer();
        CommandSource capture = new CommandSource() {
            @Override public void sendSystemMessage(Component component) {
                sink.add(component.getString());
            }
            @Override public boolean acceptsSuccess() { return true; }
            @Override public boolean acceptsFailure() { return true; }
            @Override public boolean shouldInformAdmins() { return false; }
        };
        return new CommandSourceStack(capture, Vec3.ZERO, Vec2.ZERO, helper.getLevel(),
                4, "gametest", Component.literal("gametest"), server, null);
    }

    private static void run(GameTestHelper helper,
                            com.mojang.brigadier.CommandDispatcher<CommandSourceStack> dispatcher,
                            CommandSourceStack source, String command) {
        try {
            helper.assertTrue(dispatcher.execute(command, source) == 1,
                    "'" + command + "' must execute at operator level");
        } catch (CommandSyntaxException e) {
            helper.fail("'" + command + "' must parse: " + e.getMessage());
        }
    }

    private static void assertLine(GameTestHelper helper, List<String> lines, String fragment) {
        helper.assertTrue(lines.stream().anyMatch(line -> line.contains(fragment)),
                "expected a line containing '" + fragment + "', got: " + lines);
    }

    /** Writes an aggregate through the same JSON envelope JsonBackedStore reads. */
    private static void putStore(MinecraftServer server, String name, Object value) {
        StrajaDataProvider.edit(server, name).putString("json",
                new GsonBuilder().serializeNulls().create().toJson(value));
        StrajaDataProvider.save(server, name);
    }

    /** Reads one aggregate through the same JSON envelope JsonBackedStore uses. */
    private static <T> T readStore(MinecraftServer server, String name, Class<T> type,
                                   java.util.function.Supplier<T> fallback) {
        String raw = StrajaDataProvider.data(server, name).getString("json");
        if (raw == null || raw.isEmpty()) return fallback.get();
        return new GsonBuilder().serializeNulls().create().fromJson(raw, type);
    }

    /**
     * #205: /straja setup lists every install category and /straja setup
     * verify reports an honest ready verdict. The GameTest world persists
     * between runs and other tests share it, so seeding here is strictly
     * additive — existing locations, cells and registrations are preserved.
     */
    @GameTest(template = "empty")
    public static void adminCommandsAnswerWithTheReasonOrDone(GameTestHelper helper) {
        runtime(helper);
        var dispatcher = helper.getLevel().getServer().getCommands().getDispatcher();
        List<String> lines = new ArrayList<>();
        var admin = capturingSource(helper, lines);
        try {
            helper.assertTrue(dispatcher.execute("straja settlement void no_such_id test", admin) == 0,
                    "a refused command must fail");
            helper.assertTrue(lines.size() == 1 && lines.getFirst().length() > 10,
                    "the refusal must say why, got: " + lines);
            lines.clear();
            helper.assertTrue(dispatcher.execute("straja station create gt_done Test", admin) == 1,
                    "the station must be created");
            assertLine(helper, lines, "Done: /straja station create gt_done Test");
            helper.assertTrue(dispatcher.execute("straja station remove gt_done", admin) == 1,
                    "the station must be removed");
        } catch (CommandSyntaxException e) {
            helper.fail("must parse: " + e.getMessage());
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void strajaSetupAndVerifyTrackInstallState(GameTestHelper helper) {
        var runtime = runtime(helper);
        var server = helper.getLevel().getServer();
        var dispatcher = server.getCommands().getDispatcher();
        List<String> lines = new ArrayList<>();
        var admin = capturingSource(helper, lines);

        // Whatever the leftover world state, every category must render.
        run(helper, dispatcher, admin, "straja setup");
        assertLine(helper, lines, "Commissioner:");
        assertLine(helper, lines, "Admin locations:");
        assertLine(helper, lines, "Patrol checkpoints:");
        assertLine(helper, lines, "NPCs:");
        assertLine(helper, lines, "Detention cells:");
        assertLine(helper, lines, "Economy");
        assertLine(helper, lines, "Stations:");
        helper.assertTrue(lines.stream().anyMatch(line -> line.contains("Next step:")
                        || line.contains("Setup complete")),
                "the checklist must end with a next step or the complete marker, got: " + lines);
        lines.clear();
        run(helper, dispatcher, admin, "straja setup verify");
        assertLine(helper, lines, "Post-install check");
        helper.assertTrue(lines.stream().anyMatch(line -> line.contains("ready")),
                "verify must print a verdict, got: " + lines);
        lines.clear();

        // Seed a complete install additively through the persisted stores,
        // then confirm the checklist and smoke step agree it is ready.
        SetupData setup = readStore(server, "setup", SetupData.class, SetupData::defaults);
        for (String key : SetupData.LOCATION_KEYS) {
            setup.locations.putIfAbsent(key, new SetupData.Location());
        }
        if (setup.checkpoints.isEmpty()) {
            setup.checkpoints.add(SetupData.newCheckpoint("checkpoint_1"));
        }
        for (var point : setup.checkpoints) {
            point.x = 1d; point.y = 64d; point.z = 1d;
        }
        putStore(server, "setup", setup);
        PrisonStore prison = readStore(server, "prisons", PrisonStore.class, PrisonStore::new);
        if (prison.cells.isEmpty()) {
            var cell = new Cell();
            cell.id = "cell_gametest";
            prison.cells.add(cell);
            putStore(server, "prisons", prison);
        }
        for (String role : NpcAdminService.ROLE_ORDER) {
            runtime.npcRegistry().adopt("gametest-" + role, role);
        }

        run(helper, dispatcher, admin, "straja setup");
        assertLine(helper, lines, "Setup complete");
        lines.clear();
        run(helper, dispatcher, admin, "straja setup verify");
        assertLine(helper, lines, "Setup checklist: complete");
        assertLine(helper, lines, "Station check: OK");
        // The verdict must correlate with the live doctor report either way.
        assertLine(helper, lines, runtime.v2Consistency().check("consistency").isEmpty()
                ? "ready for players"
                : "is NOT ready");
        helper.succeed();
    }

    /**
     * #203: the receptionist surface reorders around the player's state —
     * civilians lead with Apply to join, sworn members lead with duty
     * bookkeeping and admission sinks under the More button. Seeded through the
     * real players store so {@code readState} observes the transition.
     */
    @GameTest(template = "empty")
    public static void npcSurfaceReordersOnStateTransition(GameTestHelper helper) {
        var runtime = runtime(helper);
        var player = mockPlayer(helper);

        // Fresh player = civilian: admission leads, member bookkeeping sinks.
        var civilIds = NpcRoles.orderedActionIds(
                NpcRoles.RECEPTIONIST, player, helper.getLevel());
        helper.assertTrue("application-submit".equals(civilIds.get(0)),
                "civilian receptionist must lead with «Depune cererea», got: " + civilIds);
        int civilFaq = civilIds.indexOf("faq:root_receptionist");
        helper.assertTrue(civilFaq >= 0 && civilFaq < 3,
                "FAQ must be within the first three actions for civilians, index " + civilFaq);
        helper.assertTrue(civilIds.size() <= 6,
                "primary page exceeds the 6-action cap");
        var civilOverflow = NpcRoles.overflowActionIds(
                NpcRoles.RECEPTIONIST, player, helper.getLevel());
        helper.assertTrue(civilOverflow.contains("guard-status"),
                "member bookkeeping must wait under «Mai multe…» for civilians");

        // Same player sworn in: the surface reorders without losing actions.
        var state = runtime.players().state(player.getUUID());
        state.rank = Rank.TRAINEE.level();
        runtime.players().save(player.getUUID(), state);
        var memberIds = NpcRoles.orderedActionIds(
                NpcRoles.RECEPTIONIST, player, helper.getLevel());
        helper.assertTrue("guard-status".equals(memberIds.get(0)),
                "member receptionist must lead with «Stare Străjer», got: " + memberIds);
        helper.assertTrue(!memberIds.contains("application-submit"),
                "members must not see «Depune cererea» on the primary page");
        helper.assertTrue(NpcRoles.overflowActionIds(
                        NpcRoles.RECEPTIONIST, player, helper.getLevel())
                        .contains("application-submit"),
                "admission stays reachable under «Mai multe…»");

        // The overflow page navigates through the same tokenized dispatch.
        helper.assertTrue(
                NpcRoles.performAction("more:receptionist", player, helper.getLevel()),
                "the «Mai multe…» token must render the overflow page");
        helper.assertTrue(
                NpcRoles.performAction("main:receptionist", player, helper.getLevel()),
                "the «Înapoi» token must re-render the primary page");
        helper.succeed();
    }

    /**
     * LAW-002: live deep-scan proof on a real ServerPlayer — a shulker box and
     * a bundle are enumerated structurally, nested rows keep their slot path.
     */
    @GameTest(template = "empty")
    public static void checkpointDeepScanFindsNestedContraband(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var player = helper.makeMockServerPlayerInLevel();

        ItemStack box = new ItemStack(Items.SHULKER_BOX);
        box.set(net.minecraft.core.component.DataComponents.CONTAINER,
                net.minecraft.world.item.component.ItemContainerContents
                        .fromItems(List.of(new ItemStack(Items.TNT, 2))));
        player.getInventory().add(0, box);

        ItemStack bundle = new ItemStack(Items.BUNDLE);
        bundle.set(net.minecraft.core.component.DataComponents.BUNDLE_CONTENTS,
                new net.minecraft.world.item.component.BundleContents(
                        List.of(new ItemStack(Items.DIAMOND, 4))));
        player.getInventory().add(1, bundle);

        player.getInventory().offhand.set(0, new ItemStack(Items.TNT, 1));

        var scanned = new com.dwurdy.straja.adapter.out.minecraft.MinecraftDeepScanGateway(server, () -> 3)
                .scanInventory(player);
        var ids = scanned.stream().map(s -> s.slot + "=" + s.itemId).toList();

        helper.assertTrue(ids.stream().anyMatch(s -> s.equals("main:0=minecraft:shulker_box")),
                "outer shulker must appear as main:0 — got " + ids);
        helper.assertTrue(ids.stream().anyMatch(s -> s.equals("main:0>0=minecraft:tnt")),
                "nested TNT must appear under the shulker path — got " + ids);
        helper.assertTrue(ids.stream().anyMatch(s -> s.equals("main:1>0=minecraft:diamond")),
                "bundle contents must appear under the bundle path — got " + ids);
        helper.assertTrue(ids.stream().anyMatch(s -> s.equals("offhand:0=minecraft:tnt")),
                "offhand stack must appear — got " + ids);
        var nested = scanned.stream().filter(s -> s.slot.equals("main:0>0")).findFirst().orElse(null);
        helper.assertTrue(nested != null && nested.count == 2 && nested.componentsTag != null,
                "nested row must carry count + serialized components for the ledger");
        helper.succeed();
    }

    /**
     * LAW-002: a powered-open iron door is forced shut through the real
     * WorldGateway — the synchronous lockdown leg of checkpoint denial.
     */
    @GameTest(template = "empty")
    public static void checkpointDoorCloses(GameTestHelper helper) {
        var runtime = StrajaRuntime.get();
        var level = helper.getLevel();
        var lower = helper.absolutePos(new BlockPos(2, 1, 2));
        var upper = lower.above();
        var lowerState = Blocks.IRON_DOOR.defaultBlockState()
                .setValue(DoorBlock.OPEN, true)
                .setValue(DoorBlock.POWERED, true)
                .setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER);
        var upperState = lowerState.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER);
        level.setBlock(lower, lowerState, 3);
        level.setBlock(upper, upperState, 3);

        runtime.context().world().closeDoor(
                level.dimension().location().toString(), lower.getX(), lower.getY(), lower.getZ());

        helper.assertTrue(!level.getBlockState(lower).getValue(DoorBlock.OPEN),
                "lower half must close on checkpoint denial");
        helper.assertTrue(!level.getBlockState(lower).getValue(DoorBlock.POWERED),
                "powered state must clear so the door stays shut");
        helper.assertTrue(!level.getBlockState(upper).getValue(DoorBlock.OPEN),
                "upper half must close too");
        helper.succeed();
    }

    /**
     * The dig a real prisoner makes: adventure mode, one swing packet and no
     * block hit, because the client keeps that to itself.
     */
    @GameTest(template = "empty")
    public static void prisonerSwingDigs(GameTestHelper helper) {
        var runtime = runtime(helper);
        ServerLevel level = helper.getLevel();
        var dimension = level.dimension().location().toString();
        var floor = helper.absolutePos(new BlockPos(2, 1, 2));
        var dirt = floor.offset(0, 1, 2);
        level.setBlock(floor.below(), Blocks.STONE.defaultBlockState(), 3);
        level.setBlock(dirt, Blocks.DIRT.defaultBlockState(), 3);
        var player = mockPlayer(helper);
        var uuid = player.getStringUUID();
        player.setGameMode(net.minecraft.world.level.GameType.ADVENTURE);
        player.moveTo(floor.getX() + 0.5, floor.getY(), floor.getZ() + 0.5, 0f, 0f);

        var cell = new com.dwurdy.straja.domain.model.Cell();
        cell.id = "gt-dig";
        cell.dimension = dimension;
        cell.minX = floor.getX() - 1; cell.maxX = floor.getX() + 1;
        cell.minY = floor.getY(); cell.maxY = floor.getY() + 2;
        cell.minZ = floor.getZ() - 1; cell.maxZ = floor.getZ() + 1;
        var sentence = new com.dwurdy.straja.domain.model.Sentence();
        sentence.id = "gt-dig";
        sentence.targetUuid = uuid;
        sentence.status = "ACTIVE";
        sentence.cellId = cell.id;
        var prison = runtime.context().prison().read();
        prison.cells.add(cell);
        prison.sentences.add(sentence);
        runtime.context().prison().write(prison);
        var register = runtime.context().prisonerRegister().read();
        var record = new com.dwurdy.straja.domain.model.PrisonerRegisterRecord(uuid, "digger", "test");
        record.status = com.dwurdy.straja.domain.model.PrisonerStatus.IN_CELL;
        register.put(record);
        runtime.context().prisonerRegister().write(register);
        try {
            player.connection.handleAnimate(new net.minecraft.network.protocol.game.ServerboundSwingPacket(
                    net.minecraft.world.InteractionHand.MAIN_HAND));
            player.doTick();
            var tunnel = runtime.context().escapes().read()
                    .at(dimension, dirt.getX(), dirt.getY(), dirt.getZ());
            helper.assertTrue(tunnel != null && tunnel.progress == 1, "the swing must count as one dig");
        } finally {
            var after = runtime.context().prison().read();
            after.cells.removeIf(c -> c != null && "gt-dig".equals(c.id));
            after.sentences.removeIf(s -> s != null && "gt-dig".equals(s.id));
            runtime.context().prison().write(after);
            var escapes = runtime.context().escapes().read();
            escapes.tunnels.removeIf(t -> "gt-dig".equals(t.cellId));
            runtime.context().escapes().write(escapes);
        }
        helper.succeed();
    }

    /** A sprung cell lock swings a real iron door open, whichever half the cell remembers. */
    @GameTest(template = "empty")
    public static void sprungCellDoorOpens(GameTestHelper helper) {
        var runtime = StrajaRuntime.get();
        var level = helper.getLevel();
        var lower = helper.absolutePos(new BlockPos(2, 1, 2));
        var shut = Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER);
        level.setBlock(lower.below(), Blocks.STONE.defaultBlockState(), 3);
        for (var registered : new BlockPos[]{lower, lower.above()}) {
            level.setBlock(lower, shut, 18);
            level.setBlock(lower.above(), shut.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 18);
            runtime.context().world().openDoor(level.dimension().location().toString(),
                    registered.getX(), registered.getY(), registered.getZ());
            helper.assertTrue(level.getBlockState(lower).getValue(DoorBlock.OPEN)
                            && level.getBlockState(lower.above()).getValue(DoorBlock.OPEN),
                    "both halves must open");
        }
        helper.succeed();
    }

    /**
     * LAW-005 / AT5: a real end-to-end desk sale — coal leaves the seller's
     * inventory, lands in the placed chest through the real container gateway,
     * pays physical coins, and appends one immutable ledger row.
     */
    @GameTest(template = "empty")
    public static void merchantDeskTrade(GameTestHelper helper) {
        var runtime = runtime(helper);
        var level = helper.getLevel();
        var dim = level.dimension().location().toString();

        // Vanilla stand-in coins — Ady's Decorations is not on the test server.
        var policies = runtime.context().policies();
        var originalCoins = new java.util.LinkedHashMap<>(policies.coinItemIds);
        policies.coinItemIds.clear();
        policies.coinItemIds.put(1, "minecraft:iron_nugget");
        policies.coinItemIds.put(64, "minecraft:gold_nugget");
        try {
            var chestPos = helper.absolutePos(new BlockPos(2, 1, 2));
            level.setBlock(chestPos, Blocks.CHEST.defaultBlockState(), 3);
            var deskPos = helper.absolutePos(new BlockPos(1, 1, 1));

            var desks = runtime.context().merchantDesks().read();
            var desk = new com.dwurdy.straja.domain.model.MerchantDeskRecord();
            desk.id = "gt_qm";
            desk.dimension = dim;
            desk.deskPos = new com.dwurdy.straja.domain.model.StoragePoint(
                    dim, deskPos.getX(), deskPos.getY(), deskPos.getZ());
            desk.chests.add(new com.dwurdy.straja.domain.model.StoragePoint(
                    dim, chestPos.getX(), chestPos.getY(), chestPos.getZ()));
            desk.sellTable.put("minecraft:coal", 2);
            desks.put(desk);
            runtime.context().merchantDesks().write(desks);

            var seller = new VirtualPlayerGateway("desk_seller");
            seller.moveTo(deskPos.getX(), deskPos.getY(), deskPos.getZ());
            seller.giveVerified(ItemSpec.of("minecraft:coal", 10));

            helper.assertTrue(runtime.desks().sell(seller, "gt_qm", null, 0),
                    "the sale must complete: " + seller.messageLog());

            var chest = (net.minecraft.world.Container) level.getBlockEntity(chestPos);
            helper.assertTrue(chest != null, "the placed chest must resolve");
            int coal = 0;
            for (int i = 0; i < chest.getContainerSize(); i++) {
                var s = chest.getItem(i);
                if (s.is(Items.COAL)) coal += s.getCount();
            }
            helper.assertTrue(coal == 10, "all 10 coal must land in the chest — got " + coal);
            helper.assertTrue(seller.inventory().countOf("minecraft:coal") == 0,
                    "sold coal must leave the seller inventory");
            helper.assertTrue(seller.inventory().countOf("minecraft:iron_nugget") == 20,
                    "20 base units pay as 20 iron nuggets");

            var trades = runtime.context().merchantDesks().read().trades();
            helper.assertTrue(trades.stream().anyMatch(e -> "gt_qm".equals(e.deskId)
                    && e.baseUnits == 20 && e.itemsSold.getOrDefault("minecraft:coal", 0) == 10),
                    "the ledger must hold one immutable row for the sale");
        } finally {
            policies.coinItemIds.clear();
            policies.coinItemIds.putAll(originalCoins);
            var cleanup = runtime.context().merchantDesks().read();
            cleanup.remove("gt_qm");
            cleanup.trades().removeIf(e -> "gt_qm".equals(e.deskId));
            runtime.context().merchantDesks().write(cleanup);
        }
        helper.succeed();
    }

    /**
     * LAW-006 live custody: a cell arrest transfers into camp custody at the
     * intake spawn, death respawns at the dormitory, and reaching the freedom
     * price releases the prisoner at the camp's release point.
     */
    @GameTest(template = "empty")
    public static void laborCampCustody(GameTestHelper helper) {
        var runtime = runtime(helper);
        ServerLevel level = helper.getLevel();
        String dim = level.dimension().location().toString();

        var commissioner = appointCommissioner(runtime);
        commissioner.setDimension(dim);

        var min = helper.absolutePos(new BlockPos(0, -60, 0));
        var max = helper.absolutePos(new BlockPos(10, 10, 10));
        helper.assertTrue(runtime.laborCamps().register(commissioner, "gt_mine", "Test Camp",
                min.getX() + "," + min.getY() + "," + min.getZ(),
                max.getX() + "," + max.getY() + "," + max.getZ()),
                "camp registration must succeed: " + commissioner.messageLog());
        var campStore = runtime.context().laborCamps().read();
        var camp = campStore.camp("gt_mine");
        var intake = helper.absolutePos(new BlockPos(3, 1, 3));
        var dorm = helper.absolutePos(new BlockPos(5, 1, 5));
        var release = helper.absolutePos(new BlockPos(12, 1, 12));
        camp.intakeSpawn = new com.dwurdy.straja.domain.model.StoragePoint(
                dim, intake.getX(), intake.getY(), intake.getZ());
        camp.dormitorySpawn = new com.dwurdy.straja.domain.model.StoragePoint(
                dim, dorm.getX(), dorm.getY(), dorm.getZ());
        camp.releaseSpawn = new com.dwurdy.straja.domain.model.StoragePoint(
                dim, release.getX(), release.getY(), release.getZ());
        camp.freedomFlatPrice = 64;
        campStore.put(camp);
        runtime.context().laborCamps().write(campStore);

        try {
            var prisoner = mockPlayer(helper);
            var pg = gateway(prisoner);

            runtime.prison().arrest(pg, null, 1, commissioner, "gt-arrest");
            // FUN-8: place the prisoner next to the intake AFTER arrest (which
            // may relocate them into a shared-store cell) via the gateway —
            // ServerPlayer.teleportTo goes through the mock's dead connection.
            // At ~1.4 blocks the ride distance gate is deterministically closed
            // even with qualified members online from concurrent tests.
            pg.teleport(dim, min.getX() + 2, min.getY() + 61, min.getZ() + 2);
            helper.assertTrue(runtime.prison().transferToCamp(commissioner, pg, "gt_mine"),
                    "the camp transfer must succeed");

            var rec = runtime.context().prisonerRegister().read()
                    .prisoner(prisoner.getUUID().toString());
            helper.assertTrue(rec != null
                            && rec.status == com.dwurdy.straja.domain.model.PrisonerStatus.IN_CAMP
                            && "gt_mine".equals(rec.assignedCampId),
                    "transfer must register IN_CAMP custody");
            helper.assertTrue(Math.abs(prisoner.getX() - (intake.getX() + 0.5)) < 0.01,
                    "transfer must deliver at the intake spawn");

            // Death inside the camp respawns at the dormitory, custody intact.
            runtime.prisonRoleplay().onRespawn(pg);
            helper.assertTrue(Math.abs(prisoner.getX() - (dorm.getX() + 0.5)) < 0.01,
                    "respawn must land on the dormitory spawn");
            rec = runtime.context().prisonerRegister().read()
                    .prisoner(prisoner.getUUID().toString());
            helper.assertTrue(rec.status == com.dwurdy.straja.domain.model.PrisonerStatus.IN_CAMP,
                    "respawn must keep camp custody");

            // Reaching the freedom price releases at the camp release point.
            var reg = runtime.context().prisonerRegister().read();
            rec = reg.prisoner(prisoner.getUUID().toString());
            rec.laborAccount = 64;
            runtime.context().prisonerRegister().write(reg);
            helper.assertTrue(runtime.prison().checkLaborRelease(prisoner.getUUID().toString()),
                    "the labor buy-out must release the prisoner");
            rec = runtime.context().prisonerRegister().read()
                    .prisoner(prisoner.getUUID().toString());
            helper.assertTrue(rec.status
                            == com.dwurdy.straja.domain.model.PrisonerStatus.SERVED_LABOR,
                    "freedom price must mark the record SERVED_LABOR");
            helper.assertTrue(Math.abs(prisoner.getX() - (release.getX() + 0.5)) < 0.01,
                    "release must land at the camp release point");
        } finally {
            var cleanup = runtime.context().laborCamps().read();
            cleanup.remove("gt_mine");
            runtime.context().laborCamps().write(cleanup);
        }
        helper.succeed();
    }

    /**
     * LAW-007: the authoritative wanted surface — a BOLO makes a player
     * wanted, a register FUGITIVE counts even with no BOLO, and arresting the
     * suspect resolves every mark and clears wanted state.
     */
    @GameTest(template = "empty")
    public static void wantedMarksLifecycle(GameTestHelper helper) {
        var runtime = runtime(helper);
        var prisoner = mockPlayer(helper);
        var pg = gateway(prisoner);

        var bs = runtime.context().bolos().read();
        var record = new com.dwurdy.straja.domain.model.BoloRecord();
        record.id = "b-gt-1";
        record.subjectUuid = prisoner.getUUID().toString();
        record.subjectName = prisoner.getGameProfile().getName();
        record.status = com.dwurdy.straja.domain.model.BoloStatus.ACTIVE;
        bs.records.add(record);
        runtime.context().bolos().write(bs);
        helper.assertTrue(runtime.wanted().isWanted(prisoner.getUUID()),
                "an ACTIVE bolo must make the player wanted");

        var commissioner = appointCommissioner(runtime);
        commissioner.setDimension(prisoner.level().dimension().location().toString());
        runtime.prison().arrest(pg, null, 1, commissioner, "gt-wanted");

        bs = runtime.context().bolos().read();
        var own = bs.records.stream()
                .filter(r -> "b-gt-1".equals(r.id)).findFirst().orElse(null);
        helper.assertTrue(own != null && own.status
                        == com.dwurdy.straja.domain.model.BoloStatus.RESOLVED,
                "arrest must resolve the bolo as RESOLVED");
        helper.assertTrue(!runtime.wanted().isWanted(prisoner.getUUID()),
                "an arrested suspect must no longer be wanted");

        var reg = runtime.context().prisonerRegister().read();
        var rec = reg.prisoner(prisoner.getUUID().toString());
        rec.status = com.dwurdy.straja.domain.model.PrisonerStatus.FUGITIVE;
        runtime.context().prisonerRegister().write(reg);
        helper.assertTrue(runtime.wanted().isWanted(prisoner.getUUID()),
                "a register fugitive is wanted even with no active bolo");
        rec.status = com.dwurdy.straja.domain.model.PrisonerStatus.RELEASED;
        runtime.context().prisonerRegister().write(reg);
        helper.assertTrue(!runtime.wanted().isWanted(prisoner.getUUID()),
                "release must clear wanted state");
        helper.succeed();
    }

    /**
     * #246 — the artifact registry is the shared source of truth for the
     * forgery milestones: licenses gate registration, serials allocate in
     * order, and the pending window is what separates "registered" from
     * "legal".
     */
    @GameTest(template = "empty")
    public static void artifactRegistryLicensesAndPendingWindow(GameTestHelper helper) {
        var runtime = runtime(helper);
        var admin = new VirtualPlayerGateway("gt_admin");
        admin.setOp(true);
        var inspector = new VirtualPlayerGateway("gt_inspector");
        var holder = new VirtualPlayerGateway("gt_holder");
        var registry = runtime.artifactRegistry();
        boolean previousEnabled = runtime.context().policies().artifactRegistryEnabled;
        runtime.context().policies().artifactRegistryEnabled = true;
        try {
        // Idempotent on persistent test worlds: the license may already exist
        // from an earlier run of this suite.
        if (!registry.isLicensed(inspector,
                com.dwurdy.straja.domain.model.ArtifactLicenseType.INSPECTOR)) {
            helper.assertTrue(registry.grantLicense(admin, inspector, "INSPECTOR"),
                    "an admin must grant the inspector license");
        }
        helper.assertTrue(registry.register(holder, holder, "minecraft:iron_sword") == null,
                "unlicensed registration must be refused");

        String serial = registry.register(inspector, holder, "minecraft:iron_sword");
        helper.assertTrue(serial != null && serial.startsWith("RC-"),
                "a licensed inspector must receive an allocated serial, got: " + serial);
        helper.assertTrue(!registry.isLegal(serial),
                "a freshly registered artifact sits pending for the maturation window");

        int previous = runtime.context().policies().artifactPendingHours;
        runtime.context().policies().artifactPendingHours = 0;
        try {
            String instant = registry.register(inspector, holder, "minecraft:bow");
            helper.assertTrue(registry.isLegal(instant),
                    "a zero maturation window must register straight to legal");
        } finally {
            runtime.context().policies().artifactPendingHours = previous;
        }
        } finally {
            runtime.context().policies().artifactRegistryEnabled = previousEnabled;
        }
        helper.succeed();
    }

    /**
     * #247 — the forging engine on a live server: the anvil plan splits
     * licensed/unlicensed strikers, the exemplar ingredient only matches
     * data-carrying documents, and an unlicensed forge writes a FORGED
     * shadow record that can never pass as a legal registration.
     */
    @GameTest(template = "empty")
    public static void forgeryEngineAnvilPlanAndShadowRecords(GameTestHelper helper) {
        var runtime = runtime(helper);
        var admin = new VirtualPlayerGateway("gt_f_admin");
        admin.setOp(true);
        var inspector = new VirtualPlayerGateway("gt_f_inspector");
        var forger = new VirtualPlayerGateway("gt_forger");
        var registry = runtime.artifactRegistry();
        var forgery = runtime.forgery();
        var policies = runtime.context().policies();
        boolean prevRegistry = policies.artifactRegistryEnabled;
        boolean prevForgery = policies.forgeryEnabled;
        var prevArms = new java.util.ArrayList<>(policies.artifactRegulatedItemIds);
        policies.artifactRegistryEnabled = true;
        policies.forgeryEnabled = true;
        if (!policies.artifactRegulatedItemIds.contains("minecraft:iron_sword")) {
            policies.artifactRegulatedItemIds.add("minecraft:iron_sword");
        }
        try {
            if (!registry.isLicensed(inspector,
                    com.dwurdy.straja.domain.model.ArtifactLicenseType.INSPECTOR)) {
                helper.assertTrue(registry.grantLicense(admin, inspector, "INSPECTOR"),
                        "an admin must grant the inspector license");
            }

            // The anvil plan: unregulated items and unlicensed-vs-licensed split.
            helper.assertTrue(
                    forgery.planAnvilStrike(forger, "minecraft:stick", false) == null,
                    "unregulated items are not a forging operation");
            helper.assertTrue(
                    forgery.planAnvilStrike(forger, "minecraft:iron_sword", true) == null,
                    "a marked item cannot be re-struck");
            var forgedPlan = forgery.planAnvilStrike(forger, "minecraft:iron_sword", false);
            helper.assertTrue(forgedPlan != null && !forgedPlan.authentic(),
                    "an unlicensed striker must get the forged plan");
            var authenticPlan = forgery.planAnvilStrike(inspector, "minecraft:iron_sword", false);
            helper.assertTrue(authenticPlan != null && authenticPlan.authentic(),
                    "a licensed inspector must get the authentic strike");

            // The exemplar ingredient: blank items never teach a serial's shape.
            var ingredient = new com.dwurdy.straja.adapter.in.crafting.ExemplarIngredient("card");
            ItemStack blank = new ItemStack(StrajaItems.IDENTITY_CARD.get());
            helper.assertTrue(!ingredient.test(blank),
                    "a blank card must never pass as an exemplar");
            ItemStack genuine = blank.copy();
            var tag = new net.minecraft.nbt.CompoundTag();
            tag.putString("IdentityCardId", "ID-1");
            genuine.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                    net.minecraft.world.item.component.CustomData.of(tag));
            helper.assertTrue(ingredient.test(genuine),
                    "an issued card must pass as an exemplar");

            // Unlicensed forge: shadow record, authentic-space isolation.
            var outcome = forgery.forge(forger, "minecraft:iron_sword");
            helper.assertTrue(outcome != null && outcome.shadowSerial().startsWith("FRG-"),
                    "a forge attempt must write an FRG shadow record");
            var shadow = registry.find(outcome.shadowSerial());
            helper.assertTrue(shadow != null && !shadow.legalAt(Long.MAX_VALUE),
                    "a forged shadow record can never be legal");
            helper.assertTrue(outcome.marking().startsWith("#"),
                    "forged items carry a physical mark, got: " + outcome.marking());

            // The three smithing recipes loaded — proves the JSONs parsed.
            var recipes = helper.getLevel().getRecipeManager().getRecipes();
            long forgeRecipes = recipes.stream().filter(r -> r.id().getNamespace().equals("straja")
                    && r.id().getPath().startsWith("forge_")).count();
            helper.assertTrue(forgeRecipes == 3,
                    "expected 3 forge recipes loaded, found: " + forgeRecipes);

            // Pending-marker resolution: a forged smithing result carries the
            // marker until the take-hook or first inventory tick resolves it.
            var forgerEntity = helper.makeMockServerPlayerInLevel();
            ItemStack pending = new ItemStack(StrajaItems.IDENTITY_CARD.get());
            var pendingTag = new net.minecraft.nbt.CompoundTag();
            pendingTag.putString(
                    com.dwurdy.straja.adapter.in.crafting.SmithingForgeRecipe.PENDING_KEY, "1");
            ItemStack exemplarStack = new ItemStack(StrajaItems.IDENTITY_CARD.get());
            var exTag = new net.minecraft.nbt.CompoundTag();
            exTag.putString("IdentityCardId", "ID-77");
            exemplarStack.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                    net.minecraft.world.item.component.CustomData.of(exTag));
            pendingTag.put(com.dwurdy.straja.adapter.in.crafting.SmithingForgeRecipe.EXEMPLAR_KEY,
                    exemplarStack.save(forgerEntity.registryAccess(), new net.minecraft.nbt.CompoundTag()));
            pending.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                    net.minecraft.world.item.component.CustomData.of(pendingTag));
            com.dwurdy.straja.adapter.in.crafting.ForgeCrafting.resolveIfPending(
                    pending, forgerEntity);
            var resolved = pending.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
            helper.assertTrue(resolved != null
                            && !resolved.copyTag().contains(
                                    com.dwurdy.straja.adapter.in.crafting.SmithingForgeRecipe.PENDING_KEY),
                    "the pending marker must clear on resolution");
            helper.assertTrue(resolved != null
                            && !resolved.copyTag().getString(
                                    com.dwurdy.straja.application.service.ForgeryService.MARK_KEY).isBlank(),
                    "a resolved forge must carry a physical mark");
            helper.assertTrue(forgerEntity.getInventory().countItem(
                    StrajaItems.IDENTITY_CARD.get()) >= 1,
                    "the exemplar snapshot must be refunded to the forger");
        } finally {
            policies.artifactRegistryEnabled = prevRegistry;
            policies.forgeryEnabled = prevForgery;
            policies.artifactRegulatedItemIds = prevArms;
        }
        helper.succeed();
    }

    /**
     * #248 — the detection milestone on the live stack: real CUSTOM_DATA
     * components flow through the real MinecraftDeepScanGateway into
     * SnapshotItem.data, the machine reads physical marks only, the
     * inspector ladder cross-checks the registry at expertise ceilings,
     * enforcement seizes just the flagged stack and raises the system BOLO,
     * and the patrol book stamps its world-day edition.
     */
    @GameTest(template = "empty")
    public static void forgeryDetectionMachineInspectorAndPatrolBook(GameTestHelper helper) {
        var runtime = runtime(helper);
        var detection = runtime.forgeryDetection();
        var registry = runtime.artifactRegistry();
        var bolos = runtime.bolos();
        var policies = runtime.context().policies();
        var server = helper.getLevel().getServer();
        var travelerEntity = helper.makeMockServerPlayerInLevel();
        var traveler = new MinecraftPlayerGateway(server, travelerEntity.getUUID());

        var prevIds = new java.util.ArrayList<>(policies.artifactRegulatedItemIds);
        boolean prevScan = policies.artifactScanAtGates;
        boolean prevBolos = policies.bolosEnabled;
        policies.artifactScanAtGates = true;
        policies.bolosEnabled = true;
        String gun = "minecraft:iron_sword";
        String card = "straja:identity_card";
        if (!policies.artifactRegulatedItemIds.contains(gun)) {
            policies.artifactRegulatedItemIds.add(gun);
        }
        if (!policies.artifactRegulatedItemIds.contains(card)) {
            policies.artifactRegulatedItemIds.add(card);
        }
        try {
            // ---- live data bridge: real CUSTOM_DATA → SnapshotItem.data
            ItemStack markedGun = new ItemStack(Items.IRON_SWORD);
            var tag = new net.minecraft.nbt.CompoundTag();
            tag.putString(com.dwurdy.straja.application.service.ArtifactRegistryService.SERIAL_KEY, "RC-999999");
            tag.putString(com.dwurdy.straja.application.service.ArtifactRegistryService.MARK_KEY, "#RC-999999");
            markedGun.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                    net.minecraft.world.item.component.CustomData.of(tag));
            travelerEntity.getInventory().add(markedGun);

            var snapshot = runtime.context().deepScan().deepScan(travelerEntity.getUUID());
            helper.assertTrue(snapshot.stream().anyMatch(
                            i -> i.itemId.equals(gun) && !i.data(
                                    com.dwurdy.straja.application.service.ArtifactRegistryService.SERIAL_KEY).isBlank()),
                    "the deep scan must surface flat custom-data keys");

            // ---- machine verdicts: physical marks only
            var machineClean = detection.machineScan(snapshot);
            helper.assertTrue(machineClean.clean(),
                    "a plausible N3-grade mark must pass the machine");

            var absurd = snapshot.stream().filter(i -> i.itemId.equals(gun)).findFirst().orElseThrow();
            absurd.data.put(com.dwurdy.straja.application.service.ArtifactRegistryService.MARK_KEY, "#GUNS4U-13");
            helper.assertTrue(
                    detection.machineScan(snapshot).worst()
                            == com.dwurdy.straja.application.service.ForgeryDetectionService.Verdict.CRUDE,
                    "absurd marks must route to the arrest lane");

            absurd.data.put(com.dwurdy.straja.application.service.ArtifactRegistryService.MARK_KEY, "#RC-15_");
            helper.assertTrue(
                    detection.machineScan(snapshot).worst()
                            == com.dwurdy.straja.application.service.ForgeryDetectionService.Verdict.FLAGGED,
                    "malformed marks must flag without arresting");

            var unmarked = new com.dwurdy.straja.domain.model.SnapshotItem(
                    "main:9", gun, 1, "", "");
            var unmarkedScan = detection.machineScan(java.util.List.of(unmarked));
            helper.assertTrue(unmarkedScan.findings().size() == 1
                            && unmarkedScan.findings().get(0).verdict()
                            == com.dwurdy.straja.application.service.ForgeryDetectionService.Verdict.UNREGISTERED,
                    "unmarked regulated stock reads UNREGISTERED");

            // ---- inspector ceilings: registry cross-checks
            absurd.data.put(com.dwurdy.straja.application.service.ArtifactRegistryService.MARK_KEY, "#RC-999999");
            absurd.data.put(com.dwurdy.straja.application.service.ArtifactRegistryService.SERIAL_KEY, "RC-999999");
            var junior = detection.inspect(snapshot,
                    travelerEntity.getUUID().toString(),
                    com.dwurdy.straja.application.service.ForgeryDetectionService.Expertise.JUNIOR);
            helper.assertTrue(junior.findings().size() == 1,
                    "a far-fetched claim burns at JUNIOR");

            // Plant an authentic allocation so the near-miss band exists.
            var admin = new VirtualPlayerGateway("gt_d_admin");
            admin.setOp(true);
            var licensed = new VirtualPlayerGateway("gt_d_inspector");
            if (!registry.isLicensed(licensed,
                    com.dwurdy.straja.domain.model.ArtifactLicenseType.INSPECTOR)) {
                helper.assertTrue(registry.grantLicense(admin, licensed, "INSPECTOR"),
                        "grant the inspector license");
            }
            String real = registry.register(licensed, traveler, "minecraft:bow");
            helper.assertTrue(real != null, "registration must allocate a serial");
            long next = registry.nextSerialNumber();
            // Inside the near-miss band, but not a serial that another test's
            // random forgery already claimed: anyone recognises a known fake.
            String nearMiss = java.util.stream.LongStream.rangeClosed(next + 1,
                            next + com.dwurdy.straja.application.service.ForgeryDetectionService.NEAR_MISS_BAND)
                    .mapToObj(number -> "RC-0" + number)
                    .filter(serial -> !registry.hasShadowForClaim(serial))
                    .findFirst().orElseThrow();
            var near = new com.dwurdy.straja.domain.model.SnapshotItem("main:4", card, 1, "", "");
            near.data.put(com.dwurdy.straja.application.service.ArtifactRegistryService.SERIAL_KEY, nearMiss);
            near.data.put(com.dwurdy.straja.application.service.ArtifactRegistryService.MARK_KEY, "#" + nearMiss);
            helper.assertTrue(detection.inspect(java.util.List.of(near),
                            travelerEntity.getUUID().toString(),
                            com.dwurdy.straja.application.service.ForgeryDetectionService.Expertise.JUNIOR).clean(),
                    "a junior cannot read the near-miss");
            helper.assertTrue(!detection.inspect(java.util.List.of(near),
                            travelerEntity.getUUID().toString(),
                            com.dwurdy.straja.application.service.ForgeryDetectionService.Expertise.VETERAN).clean(),
                    "a veteran reads the near-miss");

            // Conflict: real serial on the wrong item/holder — EXPERT only.
            var conflict = new com.dwurdy.straja.domain.model.SnapshotItem("main:5", card, 1, "", "");
            conflict.data.put(com.dwurdy.straja.application.service.ArtifactRegistryService.SERIAL_KEY, real);
            conflict.data.put(com.dwurdy.straja.application.service.ArtifactRegistryService.MARK_KEY, "#" + real);
            helper.assertTrue(detection.inspect(java.util.List.of(conflict),
                            travelerEntity.getUUID().toString(),
                            com.dwurdy.straja.application.service.ForgeryDetectionService.Expertise.VETERAN).clean(),
                    "veterans do not read holder conflicts");
            helper.assertTrue(!detection.inspect(java.util.List.of(conflict),
                            travelerEntity.getUUID().toString(),
                            com.dwurdy.straja.application.service.ForgeryDetectionService.Expertise.EXPERT).clean(),
                    "the expert reads the ledger conflict");

            // ---- live enforcement: npcInspect seizes only the flag + hunts
            travelerEntity.getInventory().clearContent();
            ItemStack forged = new ItemStack(Items.IRON_SWORD);
            var ftag = new net.minecraft.nbt.CompoundTag();
            ftag.putString(com.dwurdy.straja.application.service.ArtifactRegistryService.SERIAL_KEY, "RC-999999");
            ftag.putString(com.dwurdy.straja.application.service.ArtifactRegistryService.MARK_KEY, "#RC-999999");
            forged.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                    net.minecraft.world.item.component.CustomData.of(ftag));
            travelerEntity.getInventory().setItem(0, forged);
            travelerEntity.getInventory().setItem(1, new ItemStack(Items.BREAD));

            var outcome = detection.npcInspect(traveler,
                    com.dwurdy.straja.application.service.ForgeryDetectionService.Expertise.JUNIOR,
                    "The Inspector", runtime.seizure(), bolos);
            helper.assertTrue(outcome.flagged(), "the booth must flag the far-fetched claim");
            helper.assertTrue(outcome.seized() == 1, "exactly the flagged stack leaves");
            helper.assertTrue(travelerEntity.getInventory().getItem(0).isEmpty(),
                    "the forged sword is confiscated");
            helper.assertTrue(travelerEntity.getInventory().getItem(1).is(Items.BREAD),
                    "the bread stays untouched");
            helper.assertTrue(bolos.active().stream().anyMatch(
                            b -> travelerEntity.getUUID().toString().equals(b.subjectUuid)),
                    "the carrier must leave wanted (system BOLO)");
            helper.assertTrue(runtime.context().audit().tail(20).stream()
                            .anyMatch(e -> "forgery_detected".equals(e.action)),
                    "the catch must reach the audit trail");
            bolos.clearFor(travelerEntity.getUUID());

            // ---- off-grid seizure: flagged stock hidden in the 2x2 craft
            // grid and on the cursor is detected AND physically lifted —
            // findings alone never confiscated it (review fix).
            travelerEntity.getInventory().clearContent();
            ItemStack craftForge = new ItemStack(Items.IRON_SWORD);
            var ctag = new net.minecraft.nbt.CompoundTag();
            ctag.putString(com.dwurdy.straja.application.service.ArtifactRegistryService.MARK_KEY, "#GUNS4U-13");
            craftForge.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                    net.minecraft.world.item.component.CustomData.of(ctag));
            travelerEntity.inventoryMenu.getCraftSlots().setItem(0, craftForge);
            var craftScan = runtime.context().deepScan().deepScan(travelerEntity.getUUID());
            helper.assertTrue(craftScan.stream().anyMatch(
                            i -> i.slot.startsWith("craft:")
                                    && "#GUNS4U-13".equals(i.data(
                                    com.dwurdy.straja.application.service.ArtifactRegistryService.MARK_KEY))),
                    "the scan must see a marked stack inside the craft grid");
            helper.assertTrue(detection.machineScan(craftScan).worst()
                            == com.dwurdy.straja.application.service.ForgeryDetectionService.Verdict.CRUDE,
                    "a crude mark in the craft grid still reads CRUDE");
            var lifted = runtime.context().deepScan().seizeAt(
                    travelerEntity.getUUID(), "craft:0");
            helper.assertTrue(lifted != null && gun.equals(lifted.itemId()),
                    "seizeAt must lift the flagged craft-grid stack");
            helper.assertTrue(travelerEntity.inventoryMenu.getCraftSlots()
                            .getItem(0).isEmpty(),
                    "the craft slot is emptied by the targeted seizure");
            travelerEntity.containerMenu.setCarried(craftForge);
            var liftedCursor = runtime.context().deepScan().seizeAt(
                    travelerEntity.getUUID(), "cursor:0");
            helper.assertTrue(liftedCursor != null && gun.equals(liftedCursor.itemId()),
                    "seizeAt must lift the cursor-carried stack");
            helper.assertTrue(travelerEntity.containerMenu.getCarried().isEmpty(),
                    "the cursor is emptied by the targeted seizure");

            // ---- patrol book: stamped edition + same-day refuse
            long day = helper.getLevel().getDayTime() / 24000L;
            helper.assertTrue(
                    com.dwurdy.straja.adapter.out.minecraft.PatrolBookSurface.issue(
                            travelerEntity, runtime.patrolGuide(), day),
                    "the first issue of today's edition must succeed");
            helper.assertTrue(
                    com.dwurdy.straja.adapter.out.minecraft.PatrolBookSurface
                            .carriedEditionDay(travelerEntity) == day,
                    "the book must carry the stamped world-day");
            helper.assertTrue(
                    !com.dwurdy.straja.adapter.out.minecraft.PatrolBookSurface.issue(
                            travelerEntity, runtime.patrolGuide(), day),
                    "a same-day reissue must be refused");
            helper.assertTrue(runtime.patrolGuide().stale(day, day + 1),
                    "yesterday's edition goes stale");

            // ---- expertise registry plumbing
            var npcUuid = travelerEntity.getUUID().toString();
            runtime.npcs().assignRole(npcUuid, "inspector");
            helper.assertTrue(runtime.npcs().setExpertise(npcUuid, "veteran").ok(),
                    "inspector expertise must persist");
            helper.assertTrue(
                    com.dwurdy.straja.application.service.ForgeryDetectionService
                            .expertiseOf("veteran")
                            == com.dwurdy.straja.application.service.ForgeryDetectionService.Expertise.VETERAN,
                    "expertise tags map to ceilings");

            // ---- officer parity on a live GuardState
            var officerState = runtime.context().players().read(travelerEntity.getUUID());
            officerState.rank = com.dwurdy.straja.domain.model.Rank.TRAINEE.level();
            officerState.duty = true;
            runtime.context().players().write(travelerEntity.getUUID(), officerState);
            helper.assertTrue(detection.officerExpertise(traveler)
                            == com.dwurdy.straja.application.service.ForgeryDetectionService.Expertise.JUNIOR,
                    "a fresh duty guard reads at JUNIOR");
            officerState.quizPassed = true;
            runtime.context().players().write(travelerEntity.getUUID(), officerState);
            helper.assertTrue(detection.officerExpertise(traveler)
                            == com.dwurdy.straja.application.service.ForgeryDetectionService.Expertise.VETERAN,
                    "a quiz-trained guard reads at VETERAN");
            officerState.duty = false;
            officerState.quizPassed = false;
            runtime.context().players().write(travelerEntity.getUUID(), officerState);
        } finally {
            policies.artifactRegulatedItemIds = prevIds;
            policies.artifactScanAtGates = prevScan;
            policies.bolosEnabled = prevBolos;
            bolos.clearFor(travelerEntity.getUUID());
        }
        helper.succeed();
    }

    /**
     * POSTER-1 live smoke: a declared spot materializes its display pair,
     * the wanted head carries the skin profile, and a resolved hunt comes
     * down — the whole flow rides the real 1 Hz server tick.
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void wantedPosterShowsAndClearsFace(GameTestHelper helper) {
        var runtime = runtime(helper);
        ServerLevel level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var admin = mockPlayer(helper);
        admin.setPos(pos.getX() + 1.5, pos.getY(), pos.getZ() + 0.5);
        var target = mockPlayer(helper);
        // The game-test world persists between runs — clear any stale spot.
        runtime.posters().posterRemove(gateway(admin), "afisaj");
        helper.assertTrue(runtime.posters().posterAdd(gateway(admin), "afisaj"),
                "the admin must declare a poster spot");
        var store = runtime.context().bounties().read();
        // The shared world churns its feed — other tests' hunts post and
        // resolve constantly — so ours is seated first in feed order and
        // the cycling index lands on it; stale copies of this record from
        // previous runs are dropped without touching anyone else's hunts.
        store.records.removeIf(r -> r != null && "gt-bounty".equals(r.id));
        var bounty = new com.dwurdy.straja.domain.model.BountyRecord();
        bounty.id = "gt-bounty";
        bounty.targetUuid = target.getStringUUID();
        bounty.targetName = target.getName().getString();
        bounty.amount = 120;
        bounty.postedAt = System.currentTimeMillis();
        bounty.expiresAt = bounty.postedAt + 7L * 24 * 60 * 60 * 1000;
        store.records.add(0, bounty);
        runtime.context().bounties().write(store);
        helper.startSequence()
                .thenIdle(30) // at least one poster sweep of the 1 Hz tick
                .thenExecute(() -> {
                    var spot = runtime.context().setup().read().posterSpots.get("afisaj");
                    var displays = level.getEntitiesOfClass(Display.class,
                            AABB.ofSize(new Vec3(spot.x, spot.y, spot.z), 6, 6, 6),
                            e -> "afisaj".equals(e.getPersistentData()
                                    .getString("strajaPoster")));
                    helper.assertTrue(displays.size() >= 2,
                            "the spot must materialize head + caption displays");
                    var head = displays.stream()
                            .filter(Display.ItemDisplay.class::isInstance)
                            .map(Display.ItemDisplay.class::cast)
                            .findFirst().orElse(null);
                    helper.assertTrue(head != null, "an ItemDisplay carries the face");
                    var tag = new net.minecraft.nbt.CompoundTag();
                    head.saveWithoutId(tag);
                    var turn = tag.getCompound("transformation").getList("left_rotation", 5);
                    helper.assertTrue(Math.abs(turn.getFloat(1)) > 0.99f,
                            "half a turn around the upright axis, or the poster shows the back of the head");
                    var stack = head.getSlot(0).get();
                    helper.assertTrue(stack.is(Items.PLAYER_HEAD),
                            "the poster wears a player head");
                    var profile = stack.get(DataComponents.PROFILE);
                    helper.assertTrue(profile != null && profile.id()
                                    .map(target.getUUID()::equals).orElse(false),
                            "the wanted skin must ride the head — offline-safe");
                    var resolve = runtime.context().bounties().read();
                    resolve.records.stream()
                            .filter(r -> r != null && "gt-bounty".equals(r.id))
                            .forEach(r -> r.status =
                            com.dwurdy.straja.domain.model.BountyStatus.CAPTURED);
                    runtime.context().bounties().write(resolve);
                })
                .thenIdle(30)
                .thenExecute(() -> {
                    var spot = runtime.context().setup().read().posterSpots.get("afisaj");
                    var heads = level.getEntitiesOfClass(Display.ItemDisplay.class,
                            AABB.ofSize(new Vec3(spot.x, spot.y, spot.z), 6, 6, 6),
                            e -> "afisaj".equals(e.getPersistentData()
                                    .getString("strajaPoster")));
                    helper.assertTrue(!heads.isEmpty(),
                            "the idle board still materializes");
                    // The hunt resolved — the board shows the next face or
                    // the idle state, but never the captured one.
                    helper.assertTrue(heads.stream().noneMatch(d -> {
                        var p = d.getSlot(0).get().get(DataComponents.PROFILE);
                        return p != null && p.id()
                                .map(target.getUUID()::equals).orElse(false);
                    }), "a captured face must come down at once");
                })
                .thenSucceed();
    }

    /**
     * MASK-1 live smoke: a wanted player in a carved pumpkin is invisible
     * to the patrol scan — the bare face on the same spot is hunted. The
     * NPC's own duty goal drives the service over real ticks; distance
     * closed is the observable, not navigation internals.
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void maskedWantedEvadesPatrolScan(GameTestHelper helper) {
        var runtime = runtime(helper);
        ServerLevel level = helper.getLevel();
        var post = helper.absolutePos(new BlockPos(1, 1, 1));
        // The empty template is air — pathfinding needs a floor under the route.
        for (int fx = post.getX() - 1; fx <= post.getX() + 10; fx++) {
            for (int fz = post.getZ() - 1; fz <= post.getZ() + 1; fz++) {
                level.setBlock(new BlockPos(fx, post.getY() - 1, fz),
                        Blocks.STONE.defaultBlockState(), 3);
            }
        }
        var npc = StrajaNpcEntity.spawn(level, post.getX() + 0.5, post.getY(),
                post.getZ() + 0.5, NpcRoles.PATRULIER, null, null);
        runtime.npcs().register(npc.getStringUUID(), NpcRoles.PATRULIER);
        var suspect = mockPlayer(helper);
        // ~4.5 blocks out — past the mask recognition radius but the
        // nearest wanted mark to the post, so the duty goal picks this
        // suspect over wanted players bleeding in from neighbour tests.
        suspect.setPos(post.getX() + 4.5, post.getY(), post.getZ() + 0.5);
        suspect.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CARVED_PUMPKIN));
        // A fugitive mark never expires, and the unique alias keeps it
        // alive when a neighbour test resolves every "test-mock-player"
        // BOLO by name — shared-world hygiene, not flavour.
        runtime.bolos().markFugitive(suspect.getStringUUID(),
                "gt-mask-suspect", "fugar", "");
        var data = runtime.context().prison().read();
        var cell = new Cell();
        cell.id = "mask_patrol_cell";
        cell.dimension = level.dimension().location().toString();
        cell.minX = post.getX() - 2; cell.maxX = post.getX() + 2;
        cell.minY = post.getY() - 2; cell.maxY = post.getY() + 4;
        cell.minZ = post.getZ() + 8; cell.maxZ = post.getZ() + 12;
        data.cells.removeIf(c -> cell.id.equalsIgnoreCase(c.id));
        data.cells.add(cell);
        runtime.context().prison().write(data);
        helper.startSequence()
                .thenIdle(60) // masked: the duty goal scans, never hunts
                .thenExecute(() -> helper.assertTrue(
                        !runtime.context().custody().read().cuffed
                                .containsKey(suspect.getStringUUID())
                                && suspect.getHealth() >= suspect.getMaxHealth(),
                        "a covered face is never struck or seized — the scan "
                                + "doesn't see the person"))
                .thenExecute(() -> {
                    suspect.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                    // A fresh officer carries no locked engagement — its
                    // first scan picks this suspect over wanted marks
                    // bleeding in from neighbour tests.
                    var second = StrajaNpcEntity.spawn(level,
                            post.getX() + 0.5, post.getY(), post.getZ() + 0.5,
                            NpcRoles.PATRULIER, null, null);
                    runtime.npcs().register(second.getStringUUID(),
                            NpcRoles.PATRULIER);
                })
                .thenIdle(60) // unmasked: the same suspect is closed on
                .thenExecute(() -> helper.assertTrue(
                        runtime.context().custody().read().cuffed
                                .containsKey(suspect.getStringUUID())
                                || suspect.getHealth() < suspect.getMaxHealth(),
                        "the bare face is hunted — struck or seized"))
                .thenSucceed();
    }
}
