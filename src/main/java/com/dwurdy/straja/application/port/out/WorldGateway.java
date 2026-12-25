package com.dwurdy.straja.application.port.out;

/**
 * Bounded read access to world blocks plus sign placement. Implemented by the
 * Minecraft adapter; the room-discovery algorithm is bounded by policy limits.
 */
public interface WorldGateway {
    /** Block info at a position, or null when the position is unreadable. */
    BlockInfo blockAt(String dimension, int x, int y, int z);

    /** Places/updates the room status sign; returns false on failure. */
    boolean setRoomSign(String dimension, int x, int y, int z, String facing,
                      String line1, String line2, String line3);

    /** Plays a bounded local notification sound. Adapters may no-op when unsupported. */
    default void playSoundAt(String dimension, double x, double y, double z,
                             double radius, String soundId) {}

    /**
     * Force-closes a door block (both halves for a full door): sets open=false
     * and powered=false. No-op for non-door blocks or unreadable chunks.
     */
    default void closeDoor(String dimension, int x, int y, int z) {}

    /**
     * Swings a door block open (both halves for a full door), iron doors
     * included. No-op for non-door blocks and doors that already stand open.
     */
    default void openDoor(String dimension, int x, int y, int z) {}

    /**
     * Removes a block without drops (FUN-9: a finished tunnel turns to air —
     * the dug block is consumed, not looted). No-op when unreadable.
     */
    default void removeBlock(String dimension, int x, int y, int z) {}

    /** Whether the server has an item with this registry id. */
    default boolean knownItem(String id) { return true; }

    /** Whether the server has an entity type with this registry id. */
    default boolean knownEntityType(String id) { return true; }

    record BlockInfo(String id, boolean air, boolean door, boolean solid) {
        public boolean traversable() {
            return !door && (air || !solid);
        }
    }
}
