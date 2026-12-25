package com.dwurdy.straja.gametest;

import com.dwurdy.straja.application.service.ArtifactRegistryService;
import com.dwurdy.straja.application.service.ForgeryService;
import com.dwurdy.straja.bootstrap.StrajaItems;
import com.dwurdy.straja.bootstrap.StrajaRuntime;
import com.dwurdy.straja.compat.CustomData;
import com.dwurdy.straja.adapter.out.minecraft.MinecraftPlayerGateway;
import com.dwurdy.straja.domain.model.Rank;
import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Goes through the game itself where the other tests post an event or call a
 * recipe: a real hit on a player and real clicks at a smithing table and an
 * anvil. On 1.20.1 the hit reaches Straja through a mixin, so an event test
 * alone would pass without it.
 */
@GameTestHolder("straja")
@PrefixGameTestTemplate(false)
public final class RealPlayGameTests {
    private static final int RESPAWN_SHIELD_TICKS = 70;

    private RealPlayGameTests() {}

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aRealHitObeysTheBatonRules(GameTestHelper helper) {
        var runtime = StrajaRuntime.get();
        var attacker = survivor(helper);
        var target = survivor(helper);
        var weak = survivor(helper);
        // Only a dedicated server reads the pvp setting; the test server starts with it off.
        helper.getLevel().getServer().setPvpAllowed(true);
        // A player who just joined cannot be hurt for 60 ticks.
        helper.runAfterDelay(RESPAWN_SHIELD_TICKS, () -> {
            attacker.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            hit(target, attacker, 4.0f);
            helper.assertTrue(target.getHealth() == 16.0f,
                    "an ordinary hit must hurt as always, health " + target.getHealth());

            attacker.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(StrajaItems.BATON.get()));
            hit(target, attacker, 4.0f);
            helper.assertTrue(target.getHealth() == 16.0f,
                    "a baton in the wrong hands must do nothing, health " + target.getHealth());

            var state = runtime.players().state(attacker.getUUID());
            state.rank = Rank.GUARD.level();
            runtime.players().save(attacker.getUUID(), state);
            // Straja rewrites this one: 4 becomes all but the last health point.
            hit(target, attacker, 4.0f);
            helper.assertTrue(target.getHealth() == 1.0f,
                    "the changed amount must reach the target, health " + target.getHealth());

            weak.setHealth(2.0f);
            hit(weak, attacker, 4.0f);
            helper.assertTrue(weak.isAlive() && weak.getHealth() == 1.0f,
                    "a lethal baton hit must leave the target at 1 health, not " + weak.getHealth());
            helper.assertTrue(runtime.custodyRoleplay().isDowned(gateway(weak)),
                    "a lethal baton hit must knock the target down");
            runtime.custodyRoleplay().recoverAfterDeath(gateway(weak));
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void theSmithingTableForgesByHand(GameTestHelper helper) {
        withForgery(() -> {
            var player = survivor(helper);
            var menu = new SmithingMenu(1, player.getInventory(), access(helper));
            var exemplar = new ItemStack(StrajaItems.IDENTITY_CARD.get());
            var issued = new CompoundTag();
            issued.putString("IdentityCardId", "ID-7");
            CustomData.set(exemplar, issued);
            place(helper, menu, 0, exemplar);
            place(helper, menu, 1, new ItemStack(StrajaItems.ARCHIVE_DOCUMENT.get()));
            place(helper, menu, 2, new ItemStack(StrajaItems.CARBON_PAPER.get()));
            var result = menu.getSlot(3).getItem();
            helper.assertTrue(result.is(StrajaItems.IDENTITY_CARD.get()),
                    "the smithing table must offer a copied identity card, got " + result);

            menu.clicked(3, 0, ClickType.PICKUP, player);
            var taken = CustomData.get(menu.getCarried());
            helper.assertTrue(taken != null
                            && !taken.copyTag().getString(ForgeryService.MARK_KEY).isBlank(),
                    "the taken copy must carry its forged mark");
            helper.assertTrue(player.getInventory().countItem(StrajaItems.IDENTITY_CARD.get()) == 1,
                    "the original card must come back to the forger");
        });
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theAnvilStampsByHand(GameTestHelper helper) {
        withForgery(() -> {
            for (var click : new ClickType[] {ClickType.PICKUP, ClickType.QUICK_MOVE}) {
                var player = survivor(helper);
                player.giveExperienceLevels(60);
                var menu = new AnvilMenu(1, player.getInventory(), access(helper));
                place(helper, menu, 0, new ItemStack(Items.IRON_SWORD));
                place(helper, menu, 1, new ItemStack(StrajaItems.SEAL_STAMP.get()));
                helper.assertTrue(menu.getSlot(2).getItem().is(Items.IRON_SWORD),
                        "the anvil must offer the stamped sword");
                menu.clicked(2, 0, click, player);
                var sword = click == ClickType.PICKUP ? menu.getCarried()
                        : player.getInventory().items.stream()
                                .filter(s -> s.is(Items.IRON_SWORD)).findFirst().orElse(ItemStack.EMPTY);
                var data = CustomData.get(sword);
                helper.assertTrue(data != null
                                && !data.copyTag().getString(ArtifactRegistryService.MARK_KEY).isBlank(),
                        "the sword must carry a mark after " + click);
            }
        });
        helper.succeed();
    }

    private static void withForgery(Runnable body) {
        var policies = StrajaRuntime.get().context().policies();
        boolean registry = policies.artifactRegistryEnabled;
        boolean forgery = policies.forgeryEnabled;
        var regulated = new ArrayList<>(policies.artifactRegulatedItemIds);
        policies.artifactRegistryEnabled = true;
        policies.forgeryEnabled = true;
        if (!regulated.contains("minecraft:iron_sword")) {
            policies.artifactRegulatedItemIds.add("minecraft:iron_sword");
        }
        try {
            body.run();
        } finally {
            policies.artifactRegistryEnabled = registry;
            policies.forgeryEnabled = forgery;
            policies.artifactRegulatedItemIds.clear();
            policies.artifactRegulatedItemIds.addAll(regulated);
        }
    }

    /** Puts a stack where a player could drop it with the mouse. */
    private static void place(GameTestHelper helper, AbstractContainerMenu menu, int slot, ItemStack stack) {
        helper.assertTrue(menu.getSlot(slot).mayPlace(stack), stack + " must fit in slot " + slot);
        menu.getSlot(slot).set(stack);
    }

    private static ContainerLevelAccess access(GameTestHelper helper) {
        return ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(new BlockPos(2, 1, 2)));
    }

    private static void hit(ServerPlayer target, ServerPlayer attacker, float amount) {
        target.invulnerableTime = 0;
        target.hurt(target.damageSources().playerAttack(attacker), amount);
    }

    private static MinecraftPlayerGateway gateway(ServerPlayer player) {
        return new MinecraftPlayerGateway(player.getServer(), player.getUUID());
    }

    private static ServerPlayer survivor(GameTestHelper helper) {
        var player = MockPlayers.inLevel(helper);
        player.setGameMode(GameType.SURVIVAL);
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        player.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        return player;
    }
}
