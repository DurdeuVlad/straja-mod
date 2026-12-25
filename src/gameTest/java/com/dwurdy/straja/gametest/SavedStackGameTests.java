package com.dwurdy.straja.gametest;

import com.dwurdy.straja.adapter.out.minecraft.MinecraftContainerGateway;
import com.dwurdy.straja.adapter.out.minecraft.MinecraftPlayerGateway;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Item stacks that went through Straja's own files or through its hands. */
@GameTestHolder("straja")
@PrefixGameTestTemplate(false)
public final class SavedStackGameTests {
    // Copied from straja_letters.dat of a world saved by Straja 1.2.1 for Minecraft 1.20.1.
    private static final String OLD_SWORD = "{Count:1b,id:\"minecraft:netherite_sword\",tag:{"
            + "AttributeModifiers:[{Amount:4.0d,AttributeName:\"generic.max_health\",Name:\"hp\",Operation:0,"
            + "Slot:\"mainhand\",UUID:[I;1,2,3,4]}],Damage:7,Enchantments:[{id:\"minecraft:sharpness\",lvl:5s},"
            + "{id:\"minecraft:mending\",lvl:1s}],display:{Lore:['{\"text\":\"A gift\"}'],"
            + "Name:'{\"text\":\"Dawnbreaker\"}'}}}";
    private static final String OLD_DIAMONDS =
            "{Count:37b,id:\"minecraft:diamond\",tag:{display:{Name:'{\"text\":\"Tax money\"}'}}}";
    private static final String OLD_BOX = "{Count:1b,id:\"minecraft:shulker_box\",tag:{BlockEntityTag:{Items:["
            + "{Count:33b,Slot:0b,id:\"minecraft:emerald\",tag:{display:{Name:'{\"text\":\"Inner\"}'}}}]},"
            + "display:{Name:'{\"text\":\"Kit\"}'}}}";
    private static final String OLD_POTION =
            "{Count:1b,id:\"minecraft:potion\",tag:{Potion:\"minecraft:strong_healing\"}}";
    private static final String OLD_NOTE =
            "{Count:1b,id:\"straja:iou_note\",tag:{debtor:\"Bob\",note:\"favor\"}}";

    private SavedStackGameTests() {}

    @GameTest(template = "empty")
    public static void stacksSavedOnMinecraft1201KeepTheirData(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.getInventory().clearContent();

        ItemStack sword = give(helper, player, "minecraft:netherite_sword", 1, OLD_SWORD);
        var enchantments = helper.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        named(helper, sword, "Dawnbreaker", 1);
        helper.assertTrue(sword.getEnchantmentLevel(enchantments.getHolderOrThrow(Enchantments.SHARPNESS)) == 5
                        && sword.getEnchantmentLevel(enchantments.getHolderOrThrow(Enchantments.MENDING)) == 1,
                "the sword keeps both enchantments, got " + sword.getComponentsPatch());
        helper.assertTrue(sword.getDamageValue() == 7, "the sword keeps its damage");
        helper.assertTrue(sword.get(DataComponents.LORE).lines().size() == 1, "the sword keeps its lore");

        named(helper, give(helper, player, "minecraft:diamond", 37, OLD_DIAMONDS), "Tax money", 37);

        ItemStack box = give(helper, player, "minecraft:shulker_box", 1, OLD_BOX);
        named(helper, box, "Kit", 1);
        var contents = box.get(DataComponents.CONTAINER).nonEmptyStream().toList();
        helper.assertTrue(contents.size() == 1, "the box keeps its contents, got " + contents);
        named(helper, contents.getFirst(), "Inner", 33);

        ItemStack potion = give(helper, player, "minecraft:potion", 1, OLD_POTION);
        helper.assertTrue(potion.get(DataComponents.POTION_CONTENTS).is(Potions.STRONG_HEALING),
                "the potion keeps its effect");

        ItemStack note = give(helper, player, "straja:iou_note", 1, OLD_NOTE);
        var data = note.get(DataComponents.CUSTOM_DATA);
        helper.assertTrue(data != null && data.copyTag().getString("debtor").equals("Bob"),
                "the note keeps the debtor, got " + note.getComponentsPatch());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void stacksSavedHereComeBackTheSame(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.getInventory().clearContent();
        ItemStack coins = new ItemStack(Items.DIAMOND, 37);
        coins.set(DataComponents.CUSTOM_NAME, Component.literal("Tax money"));
        String saved = coins.save(player.registryAccess()).toString();
        named(helper, give(helper, player, "minecraft:diamond", 5, saved), "Tax money", 5);
        // Text that cannot be read still gives the right number of the right item.
        ItemStack plain = give(helper, player, "minecraft:emerald", 12, "{broken");
        helper.assertTrue(plain.is(Items.EMERALD) && plain.getCount() == 12, "expected 12 emeralds, got " + plain);
        helper.succeed();
    }

    /** The text holds the whole seized stack; the ground gets only what did not fit in the chest. */
    @GameTest(template = "empty")
    public static void overflowDropsOnlyWhatDidNotFit(GameTestHelper helper) {
        BlockPos chest = new BlockPos(2, 1, 2);
        helper.setBlock(chest, Blocks.CHEST);
        BlockPos at = helper.absolutePos(chest);
        String dimension = helper.getLevel().dimension().location().toString();
        var containers = new MinecraftContainerGateway(helper.getLevel().getServer());
        helper.assertTrue(containers.insertStack(dimension, at.getX(), at.getY(), at.getZ(),
                "minecraft:stone", 26 * 64, null) == 0, "26 slots of stone must fit");
        ItemStack ore = new ItemStack(Items.DIAMOND, 64);
        String saved = ore.save(helper.getLevel().registryAccess()).toString();
        containers.insertStack(dimension, at.getX(), at.getY(), at.getZ(), "minecraft:diamond", 40, null);

        int left = containers.insertStack(dimension, at.getX(), at.getY(), at.getZ(),
                "minecraft:diamond", 64, saved);
        helper.assertTrue(left == 40, "24 of 64 diamonds fit, got left " + left);
        containers.dropStack(dimension, at.getX(), at.getY(), at.getZ(), "minecraft:diamond", left, saved);

        int dropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(2)).stream()
                .filter(e -> e.getItem().is(Items.DIAMOND)).mapToInt(e -> e.getItem().getCount()).sum();
        helper.assertTrue(dropped == 40, "40 diamonds must lie on the ground, got " + dropped);
        helper.succeed();
    }

    /** Gives a stack the way letters and the prison do, and returns what arrived. */
    private static ItemStack give(GameTestHelper helper, ServerPlayer player, String itemId, int count, String snbt) {
        new MinecraftPlayerGateway(helper.getLevel().getServer(), player.getUUID()).giveStack(itemId, count, snbt);
        Item item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                net.minecraft.resources.ResourceLocation.parse(itemId));
        ItemStack got = player.getInventory().items.stream().filter(s -> s.is(item)).findFirst()
                .orElse(ItemStack.EMPTY);
        helper.assertTrue(!got.isEmpty(), itemId + " must arrive");
        return got;
    }

    private static void named(GameTestHelper helper, ItemStack stack, String name, int count) {
        helper.assertTrue(stack.getHoverName().getString().equals(name) && stack.getCount() == count,
                "expected " + count + " x " + name + ", got " + stack + " " + stack.getComponentsPatch());
    }
}
