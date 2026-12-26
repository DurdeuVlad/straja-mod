package com.dwurdy.straja.gametest;

import com.dwurdy.straja.adapter.out.minecraft.MinecraftDeepScanGateway;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * A search must also find what a prisoner wears in Curios slots. Straja reads
 * those by reflection and stays quiet when that fails, so only a run with the
 * real mod shows whether it works.
 */
@GameTestHolder("straja")
@PrefixGameTestTemplate(false)
public final class CuriosSearchGameTests {
    private CuriosSearchGameTests() {}

    @GameTest(template = "empty")
    public static void aSearchFindsAndTakesAWornRing(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var gateway = new MinecraftDeepScanGateway(server, () -> 3);
        ServerPlayer prisoner = MockPlayers.inLevel(helper);
        helper.runAfterDelay(5, () -> {
            wearRing(prisoner);
            helper.assertTrue(gateway.deepScan(prisoner.getUUID()).stream()
                    .anyMatch(item -> item.itemId.equals("minecraft:diamond")),
                    "the search must see the worn ring");

            var taken = gateway.seizeAt(prisoner.getUUID(), "curios:0");
            helper.assertTrue(taken != null, "one ring slot must be seizable");
            helper.assertTrue(gateway.deepScan(prisoner.getUUID()).isEmpty(),
                    "the ring must be gone after it was taken");

            wearRing(prisoner);
            helper.assertTrue(gateway.seizeAll(prisoner.getUUID()).size() == 1,
                    "a full seizure must take the ring too");
            helper.assertTrue(gateway.deepScan(prisoner.getUUID()).isEmpty(),
                    "nothing may stay behind after a full seizure");
            helper.succeed();
        });
    }

    private static void wearRing(ServerPlayer player) {
        player.getServer().getCommands().performPrefixedCommand(
                player.createCommandSourceStack().withPermission(4),
                "curios replace ring 0 @s with minecraft:diamond");
    }
}
