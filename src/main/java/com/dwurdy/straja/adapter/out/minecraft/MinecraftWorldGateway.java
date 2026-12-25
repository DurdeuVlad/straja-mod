package com.dwurdy.straja.adapter.out.minecraft;

import com.dwurdy.straja.application.port.out.WorldGateway;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;

/** Minecraft world → WorldGateway (bounded block reads + sign placement). */
public class MinecraftWorldGateway implements WorldGateway {
    private final MinecraftServer server;

    public MinecraftWorldGateway(MinecraftServer server) {
        this.server = server;
    }

    private ServerLevel level(String dimension) {
        if (dimension == null || dimension.isBlank()) return server.overworld();
        ResourceLocation id = ResourceLocation.tryParse(dimension);
        if (id == null) return null;
        return server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
    }

    @Override public boolean knownItem(String id) {
        var key = ResourceLocation.tryParse(id);
        return key != null && net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(key);
    }

    @Override public boolean knownEntityType(String id) {
        var key = ResourceLocation.tryParse(id);
        return key != null && net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(key);
    }

    @Override public BlockInfo blockAt(String dimension, int x, int y, int z) {
        ServerLevel level = level(dimension);
        if (level == null) return null;
        var pos = new BlockPos(x, y, z);
        var state = level.getBlockState(pos);
        String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
        boolean air = state.isAir();
        boolean door = state.getBlock() instanceof DoorBlock;
        // Solid means that nobody walks through it: cell bars and windows close a room like a wall does.
        boolean solid = state.isSolidRender(level, pos) || state.isCollisionShapeFullBlock(level, pos)
                || state.getBlock() instanceof net.minecraft.world.level.block.IronBarsBlock
                || state.getBlock() instanceof net.minecraft.world.level.block.WallBlock;
        return new BlockInfo(id, air, door, solid);
    }

    @Override public void closeDoor(String dimension, int x, int y, int z) {
        ServerLevel level = level(dimension);
        if (level == null) return;
        // Iterate both vertical halves — a door can be registered at either.
        for (int dy = 0; dy <= 1; dy++) {
            var pos = new BlockPos(x, y + dy, z);
            var state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof DoorBlock)) continue;
            if (!state.getValue(DoorBlock.OPEN) && !state.getValue(DoorBlock.POWERED)) continue;
            level.setBlock(pos,
                    state.setValue(DoorBlock.OPEN, false).setValue(DoorBlock.POWERED, false),
                    3);
        }
    }

    @Override public void openDoor(String dimension, int x, int y, int z) {
        ServerLevel level = level(dimension);
        if (level == null) return;
        // A door can be registered at either half; the game moves the other one along.
        for (int dy = 0; dy <= 1; dy++) {
            var pos = new BlockPos(x, y + dy, z);
            var state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof DoorBlock door)) continue;
            door.setOpen(null, level, state, pos, true);
            return;
        }
    }

    @Override public void removeBlock(String dimension, int x, int y, int z) {
        ServerLevel level = level(dimension);
        if (level == null) return;
        level.removeBlock(new BlockPos(x, y, z), false);
    }

    @Override public boolean setRoomSign(String dimension, int x, int y, int z, String facing,
                                       String line1, String line2, String line3) {
        ServerLevel level = level(dimension);
        if (level == null) return false;
        try {
            BlockPos pos = new BlockPos(x, y, z);
            var state = Blocks.OAK_WALL_SIGN.defaultBlockState();
            DirectionProperty prop = BlockStateProperties.HORIZONTAL_FACING;
            var direction = switch (facing == null ? "north" : facing.toLowerCase(java.util.Locale.ROOT)) {
                case "east" -> net.minecraft.core.Direction.EAST;
                case "south" -> net.minecraft.core.Direction.SOUTH;
                case "west" -> net.minecraft.core.Direction.WEST;
                default -> net.minecraft.core.Direction.NORTH;
            };
            state = state.setValue(prop, direction);
            level.setBlock(pos, state, 3);
            var entity = level.getBlockEntity(pos);
            if (entity instanceof SignBlockEntity sign) {
                SignText text = new SignText()
                        .setMessage(0, Component.literal(line1))
                        .setMessage(1, Component.literal(line2))
                        .setMessage(2, Component.literal(line3));
                sign.setText(text, true);
            }
            return true;
        } catch (RuntimeException error) {
            return false;
        }
    }

    @Override public void playSoundAt(String dimension, double x, double y, double z,
                                      double radius, String soundId) {
        ServerLevel level = level(dimension);
        ResourceLocation id = ResourceLocation.tryParse(soundId);
        if (level == null || id == null || radius <= 0) return;
        var sound = net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.get(id);
        if (sound == null) return;
        double rangeSquared = radius * radius;
        for (var player : level.players()) {
            double dx = player.getX() - x, dy = player.getY() - y, dz = player.getZ() - z;
            if (dx * dx + dy * dy + dz * dz <= rangeSquared) {
                player.playNotifySound(sound, SoundSource.PLAYERS, 1.0f, 1.0f);
            }
        }
    }
}
