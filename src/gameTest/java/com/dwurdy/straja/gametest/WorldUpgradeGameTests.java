package com.dwurdy.straja.gametest;

import com.mojang.datafixers.DSL;
import com.mojang.serialization.Dynamic;
import com.dwurdy.straja.adapter.in.npc.WorldUpgradeEntities;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/** Mobs of a world that moves here from Minecraft 1.20.1. */
@GameTestHolder("straja")
@PrefixGameTestTemplate(false)
public final class WorldUpgradeGameTests {
    private static final int MINECRAFT_1_20_1 = 3465;
    private static final String GEAR = "HandItems:[{id:\"minecraft:diamond_sword\",Count:1b,tag:{Damage:9,"
            + "display:{Name:'{\"text\":\"Hidden\"}'},Enchantments:[{id:\"minecraft:sharpness\",lvl:4s}]}},{}],"
            + "ArmorItems:[{},{},{},{id:\"minecraft:iron_helmet\",Count:1b,tag:{Damage:17}}]";

    private WorldUpgradeGameTests() {}

    @GameTest(template = "empty")
    public static void worldUpgradeKnowsEveryEntity(GameTestHelper helper) {
        Set<String> registered = BuiltInRegistries.ENTITY_TYPE.keySet().stream()
                .filter(id -> id.getNamespace().equals("straja"))
                .map(Object::toString)
                .collect(Collectors.toSet());
        helper.assertValueEqual(Set.copyOf(WorldUpgradeEntities.IDS), registered,
                "entities known to the world upgrade");
        helper.succeed();
    }

    /** One entity the upgrade does not know used to strip the gear of every mob in the chunk. */
    @GameTest(template = "empty")
    public static void mobsFrom1201KeepTheirGear(GameTestHelper helper) throws Exception {
        for (String id : WorldUpgradeEntities.IDS) {
            CompoundTag chunk = TagParser.parseTag("{DataVersion:" + MINECRAFT_1_20_1 + ",Position:[I;0,0],Entities:["
                    + "{id:\"minecraft:zombie\"," + GEAR + "},{id:\"" + id + "\"," + GEAR + "}]}");
            Tag upgraded = DataFixers.getDataFixer().update(References.ENTITY_CHUNK,
                    new Dynamic<>(NbtOps.INSTANCE, chunk), MINECRAFT_1_20_1,
                    SharedConstants.getCurrentVersion().getDataVersion().getVersion()).getValue();
            ListTag mobs = ((CompoundTag) upgraded).getList("Entities", Tag.TAG_COMPOUND);
            helper.assertValueEqual(mobs.size(), 2, "mobs in the chunk with " + id);
            for (int i = 0; i < mobs.size(); i++) {
                CompoundTag mob = mobs.getCompound(i);
                String who = mob.getString("id") + " next to " + id;
                CompoundTag sword = mob.getList("HandItems", Tag.TAG_COMPOUND).getCompound(0).getCompound("components");
                helper.assertValueEqual(sword.getCompound("minecraft:enchantments").getCompound("levels")
                        .getInt("minecraft:sharpness"), 4, "sharpness on the sword of " + who);
                helper.assertValueEqual(sword.getInt("minecraft:damage"), 9, "damage of the sword of " + who);
                helper.assertTrue(sword.getString("minecraft:custom_name").contains("Hidden"),
                        "the sword of " + who + " keeps its name, got " + sword);
                helper.assertValueEqual(mob.getList("ArmorItems", Tag.TAG_COMPOUND).getCompound(3)
                        .getCompound("components").getInt("minecraft:damage"), 17, "damage of the helmet of " + who);
            }
        }
        helper.succeed();
    }

    /** Forge kept the poster tag in a place NeoForge does not read; untagged posters are never taken down. */
    @GameTest(template = "empty")
    public static void posterFrom1201IsStillAPoster(GameTestHelper helper) throws Exception {
        for (String id : new String[] {"minecraft:text_display", "minecraft:item_display"}) {
            var poster = EntityType.loadEntityRecursive(
                    TagParser.parseTag("{id:\"" + id + "\",ForgeData:{strajaPoster:\"board1\",othermod:1b}}"),
                    helper.getLevel(), entity -> entity);
            helper.assertTrue(poster != null, id + " loads");
            helper.assertValueEqual(poster.getPersistentData(), TagParser.parseTag("{strajaPoster:\"board1\"}"),
                    "tags on the " + id);
        }
        helper.succeed();
    }

    /**
     * Structure files of other mods are often this old, or carry no version at all (which
     * counts as 500). A wrong entry in the upgrade makes the first of them throw and the
     * next one wait forever, so each gets a time limit.
     */
    @GameTest(template = "empty")
    public static void dataFromBefore113StillUpgrades(GameTestHelper helper) throws Exception {
        String zombie = "{id:\"minecraft:zombie\",HandItems:[{id:\"minecraft:diamond_sword\",Count:1b,"
                + "tag:{ench:[{id:16s,lvl:4s}]}},{}]}";
        String structure = "{size:[I;1,1,1],palette:[{Name:\"minecraft:air\"}],blocks:[],entities:[{nbt:" + zombie + "}]}";
        for (int version : new int[] {500, 1343}) {
            upgradeInTime(References.STRUCTURE, structure, version);
            String upgraded = upgradeInTime(References.ENTITY, zombie, version).toString();
            // Version 500 still used the entity id "Zombie", so only 1343 knows this mob.
            if (version == 1343) {
                helper.assertTrue(upgraded.contains("minecraft:sharpness"),
                        "a zombie from Minecraft 1.12.2 keeps its enchanted sword, got " + upgraded);
            }
        }
        helper.succeed();
    }

    private static Tag upgradeInTime(DSL.TypeReference type, String saved, int version) throws Exception {
        CompoundTag tag = TagParser.parseTag(saved);
        return CompletableFuture.supplyAsync(() -> DataFixers.getDataFixer().update(type,
                new Dynamic<Tag>(NbtOps.INSTANCE, tag), version,
                SharedConstants.getCurrentVersion().getDataVersion().getVersion()).getValue())
                .get(30, TimeUnit.SECONDS);
    }
}
