package com.dwurdy.straja.gametest;

import com.dwurdy.straja.application.service.ArtifactRegistryService;
import com.dwurdy.straja.application.service.ForgeryService;
import com.dwurdy.straja.bootstrap.StrajaItems;
import com.dwurdy.straja.bootstrap.StrajaRuntime;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Goes through the game itself where the other tests post an event or call a
 * recipe: real clicks at a smithing table and an anvil.
 */
@GameTestHolder("straja")
@PrefixGameTestTemplate(false)
public final class RealPlayGameTests {
    private static final List<ClickType> TAKES = List.of(ClickType.PICKUP, ClickType.QUICK_MOVE);

    private RealPlayGameTests() {}

    @GameTest(template = "empty")
    public static void theSmithingTableForgesByHand(GameTestHelper helper) {
        withForgery(() -> {
            for (var click : TAKES) {
                var player = survivor(helper);
                var menu = new SmithingMenu(1, player.getInventory(), access(helper));
                var exemplar = new ItemStack(StrajaItems.IDENTITY_CARD.get());
                var issued = new CompoundTag();
                issued.putString("IdentityCardId", "ID-7");
                exemplar.set(DataComponents.CUSTOM_DATA, CustomData.of(issued));
                place(helper, menu, 0, exemplar);
                place(helper, menu, 1, new ItemStack(StrajaItems.ARCHIVE_DOCUMENT.get()));
                place(helper, menu, 2, new ItemStack(StrajaItems.CARBON_PAPER.get()));
                var result = menu.getSlot(3).getItem();
                helper.assertTrue(result.is(StrajaItems.IDENTITY_CARD.get()),
                        "the smithing table must offer a copied identity card, got " + result);

                menu.clicked(3, 0, click, player);
                // A shift-clicked copy gets its mark on the next inventory tick.
                player.getInventory().tick();
                var cards = new ArrayList<>(player.getInventory().items);
                cards.add(menu.getCarried());
                cards.removeIf(s -> !s.is(StrajaItems.IDENTITY_CARD.get()));
                helper.assertTrue(cards.stream().filter(s -> !tag(s, ForgeryService.MARK_KEY).isBlank())
                        .count() == 1, "the copy must carry its forged mark after " + click);
                helper.assertTrue(cards.stream().filter(s -> tag(s, "IdentityCardId").equals("ID-7"))
                        .count() == 1, "the original card must come back to the forger after " + click);
                helper.assertTrue(cards.stream().mapToInt(ItemStack::getCount).sum() == 2,
                        "one copy and one original, not " + cards + " after " + click);
            }
        });
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theAnvilStampsByHand(GameTestHelper helper) {
        withForgery(() -> {
            for (var click : TAKES) {
                var player = survivor(helper);
                player.giveExperienceLevels(60);
                // An older, unstamped sword must not catch the mark.
                player.getInventory().setItem(20, new ItemStack(Items.IRON_SWORD));
                var menu = new AnvilMenu(1, player.getInventory(), access(helper));
                place(helper, menu, 0, new ItemStack(Items.IRON_SWORD));
                place(helper, menu, 1, new ItemStack(StrajaItems.SEAL_STAMP.get()));
                helper.assertTrue(menu.getSlot(2).getItem().is(Items.IRON_SWORD),
                        "the anvil must offer the stamped sword");
                menu.clicked(2, 0, click, player);

                var swords = new ArrayList<>(player.getInventory().items);
                swords.add(menu.getCarried());
                swords.removeIf(s -> !s.is(Items.IRON_SWORD));
                helper.assertTrue(swords.size() == 2, "two swords after " + click + ", not " + swords);
                var marked = swords.stream()
                        .filter(s -> !tag(s, ArtifactRegistryService.MARK_KEY).isBlank()).toList();
                helper.assertTrue(marked.size() == 1,
                        "one sword must carry a mark after " + click + ", not " + marked.size());
                helper.assertTrue(marked.get(0) != player.getInventory().getItem(20),
                        "the struck sword must carry the mark, not the older one");
                helper.assertTrue(swords.stream().allMatch(s -> tag(s, "StrajaAnvilPending").isEmpty()),
                        "no helper data may stay on a sword after " + click);
                helper.assertTrue(player.experienceLevel < 60, "the strike must cost levels");
            }
        });
        helper.succeed();
    }

    private static String tag(ItemStack stack, String key) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? "" : data.copyTag().getString(key);
    }

    private static void withForgery(Runnable body) {
        var policies = StrajaRuntime.get().context().policies();
        boolean registry = policies.artifactRegistryEnabled;
        boolean forgery = policies.forgeryEnabled;
        var regulated = policies.artifactRegulatedItemIds;
        policies.artifactRegistryEnabled = true;
        policies.forgeryEnabled = true;
        policies.artifactRegulatedItemIds = new ArrayList<>(regulated);
        policies.artifactRegulatedItemIds.add("minecraft:iron_sword");
        try {
            body.run();
        } finally {
            policies.artifactRegistryEnabled = registry;
            policies.forgeryEnabled = forgery;
            policies.artifactRegulatedItemIds = regulated;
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

    private static ServerPlayer survivor(GameTestHelper helper) {
        var player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        player.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        return player;
    }
}
