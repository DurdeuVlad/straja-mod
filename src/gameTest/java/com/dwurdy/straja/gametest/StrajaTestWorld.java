package com.dwurdy.straja.gametest;

import net.minecraft.Util;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.gametest.GameTestHolder;

/**
 * Waits before each batch until the chunks of its tests run.
 *
 * <p>Minecraft 1.20.1 starts the tests at once, while chunks at the edge of the
 * grid may stay asleep for most of a test's time: guards there never move and
 * dropped items cannot be found. 1.21 waits on its own, so this class exists
 * only on the 1.20.1 branch. It takes the place of the chunk watchdog that
 * main needs for the 1.21 wait.</p>
 */
@GameTestHolder("straja")
public final class StrajaTestWorld {
    private static final long PATIENCE_MS = 60_000;

    private StrajaTestWorld() {}

    @BeforeBatch(batch = "defaultBatch")
    public static void wakeDefault(ServerLevel level) {
        wake(level);
    }

    /** The isolated AT10 batch (see LawAcceptanceGameTests). */
    @BeforeBatch(batch = "debtAt10")
    public static void wakeDebtAt10(ServerLevel level) {
        wake(level);
    }

    /** The isolated AT11 batch (see LawAcceptanceGameTests). */
    @BeforeBatch(batch = "protocolAt11")
    public static void wakeProtocolAt11(ServerLevel level) {
        wake(level);
    }

    /** The isolated reset-all batch (see StrajaGameTests). */
    @BeforeBatch(batch = "resetAll")
    public static void wakeResetAll(ServerLevel level) {
        wake(level);
    }

    private static void wake(ServerLevel level) {
        long until = Util.getMillis() + PATIENCE_MS;
        while (!level.getForcedChunks().longStream().allMatch(chunk -> awake(level, chunk))) {
            if (Util.getMillis() > until) {
                throw new IllegalStateException("the test chunks never woke up");
            }
            // Loading needs all three: chunk work, the server's own queue, which
            // reads the entities, and a level tick, which takes them in. No test
            // has started yet, so none of them loses time to it.
            while (level.getChunkSource().pollTask()) {
                // more chunk work may be ready
            }
            long pause = Util.getMillis() + 5;
            level.getServer().managedBlock(() -> Util.getMillis() > pause);
            level.tick(() -> true);
        }
    }

    /** Do scheduled ticks and entity searches work in this chunk? */
    private static boolean awake(ServerLevel level, long chunk) {
        return level.areEntitiesLoaded(chunk) && level.getChunkSource().isPositionTicking(chunk);
    }
}
