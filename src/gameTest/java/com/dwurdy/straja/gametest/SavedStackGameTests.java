package com.dwurdy.straja.gametest;

import com.dwurdy.straja.adapter.out.minecraft.MinecraftContainerGateway;
import com.dwurdy.straja.adapter.out.minecraft.MinecraftPlayerGateway;
import com.dwurdy.straja.bootstrap.StrajaItems;
import com.dwurdy.straja.bootstrap.StrajaRuntime;
import com.dwurdy.straja.domain.model.PrisonerRegisterRecord;
import com.dwurdy.straja.domain.model.PrisonerStatus;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Item stacks that went through Straja's hands. */
@GameTestHolder("straja")
@PrefixGameTestTemplate(false)
public final class SavedStackGameTests {
    private SavedStackGameTests() {}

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
        String saved = new ItemStack(Items.DIAMOND, 64).save(new CompoundTag()).toString();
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

    @GameTest(template = "empty")
    public static void anIouNoteRecordsItsSignerAndText(GameTestHelper helper) {
        var runtime = StrajaRuntime.get();
        ServerPlayer debtor = MockPlayers.inLevel(helper);
        ServerPlayer creditor = MockPlayers.inLevel(helper);
        try {
            book(debtor, "iou_debtor");
            book(creditor, "iou_creditor");
            runtime.prisonJobs().iou(new MinecraftPlayerGateway(debtor.server, debtor.getUUID()),
                    "iou_creditor", "a clean cell");
            ItemStack note = creditor.getInventory().items.stream()
                    .filter(s -> s.is(StrajaItems.IOU_NOTE.get())).findFirst().orElse(ItemStack.EMPTY);
            helper.assertTrue(note.getCount() == 1, "the creditor must hold one note, got " + note);
            helper.assertTrue(note.getTag() != null && note.getTag().getString("note").equals("a clean cell")
                            && note.getTag().getString("debtor").equals(debtor.getGameProfile().getName()),
                    "the note must name its signer and text, got " + note.getTag());
        } finally {
            var register = runtime.context().prisonerRegister().read();
            register.prisoners().remove(debtor.getUUID().toString());
            register.prisoners().remove(creditor.getUUID().toString());
            runtime.context().prisonerRegister().write(register);
        }
        helper.succeed();
    }

    private static void book(ServerPlayer player, String name) {
        var repository = StrajaRuntime.get().context().prisonerRegister();
        var register = repository.read();
        var record = new PrisonerRegisterRecord(player.getUUID().toString(), name, "test");
        record.status = PrisonerStatus.IN_CELL;
        register.put(record);
        repository.write(register);
    }
}
