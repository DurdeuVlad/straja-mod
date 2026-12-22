package com.dwurdy.straja.application.service;

import com.dwurdy.straja.application.port.out.WorldGateway;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/** Finds the closed interior around a clicked block with a bounded flood fill. */
final class EnclosedSpace {
    /** Inclusive interior bounds. */
    record Box(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        /** Whether the block is inside the space or part of its shell. */
        boolean touches(int x, int y, int z) {
            return x >= minX - 1 && x <= maxX + 1 && y >= minY - 1 && y <= maxY + 1
                    && z >= minZ - 1 && z <= maxZ + 1;
        }
    }

    private record Pos(int x, int y, int z) {}

    private static final int[][] SIDES = {{0, 1, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, -1, 0}};

    private EnclosedSpace() {}

    /** The closed space that holds or borders both blocks, or null when there is none. */
    static Box around(WorldGateway world, String dimension, int[] a, int[] b, int maxSize, int maxBlocks) {
        // A click lands on a wall, the floor or the ceiling, so the space starts next to it. A wall
        // corner touches the inside only diagonally, hence every neighbour of the clicked block.
        Set<Pos> tried = new HashSet<>();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    var start = new Pos(a[0] + dx, a[1] + dy, a[2] + dz);
                    if (tried.contains(start)) continue;
                    Box box = fill(world, dimension, start, maxSize, maxBlocks, tried);
                    if (box != null && box.touches(a[0], a[1], a[2]) && box.touches(b[0], b[1], b[2])) {
                        return box;
                    }
                }
            }
        }
        return null;
    }

    private static Box fill(WorldGateway world, String dimension, Pos start, int maxSize, int maxBlocks,
                            Set<Pos> tried) {
        Set<Pos> seen = new HashSet<>();
        ArrayDeque<Pos> queue = new ArrayDeque<>();
        if (!open(world, dimension, start)) return null;
        seen.add(start);
        queue.add(start);
        int minX = start.x, minY = start.y, minZ = start.z, maxX = start.x, maxY = start.y, maxZ = start.z;
        boolean closed = true;
        while (closed && !queue.isEmpty()) {
            Pos p = queue.poll();
            minX = Math.min(minX, p.x); maxX = Math.max(maxX, p.x);
            minY = Math.min(minY, p.y); maxY = Math.max(maxY, p.y);
            minZ = Math.min(minZ, p.z); maxZ = Math.max(maxZ, p.z);
            closed = maxX - minX < maxSize && maxY - minY < maxSize && maxZ - minZ < maxSize
                    && seen.size() <= maxBlocks;
            for (int[] side : SIDES) {
                var next = new Pos(p.x + side[0], p.y + side[1], p.z + side[2]);
                if (!seen.contains(next) && open(world, dimension, next)) {
                    seen.add(next);
                    queue.add(next);
                }
            }
        }
        tried.addAll(seen);
        return closed ? new Box(minX, minY, minZ, maxX, maxY, maxZ) : null;
    }

    private static boolean open(WorldGateway world, String dimension, Pos p) {
        var block = world.blockAt(dimension, p.x, p.y, p.z);
        return block != null && block.traversable();
    }
}
