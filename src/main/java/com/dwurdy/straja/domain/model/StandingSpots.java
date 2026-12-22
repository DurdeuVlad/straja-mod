package com.dwurdy.straja.domain.model;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/** Picks separate places for several officials who share one configured location. */
public final class StandingSpots {
    public record Spot(int x, int y, int z) {}

    private static final int RADIUS = 6;

    private StandingSpots() {}

    /**
     * Up to {@code count} spots that can be walked to from the origin, nearest first, with a free
     * block between them, the origin and everyone in {@code taken}. Walking keeps the officials in
     * the room: a wall or a closed door ends the search.
     */
    public static List<Spot> around(Spot origin, int count, Collection<Spot> taken, Predicate<Spot> standable) {
        List<Spot> chosen = new ArrayList<>();
        List<Spot> occupied = new ArrayList<>(taken);
        occupied.add(origin);
        Set<Spot> seen = new HashSet<>();
        ArrayDeque<Spot> queue = new ArrayDeque<>();
        seen.add(origin);
        queue.add(origin);
        while (!queue.isEmpty() && chosen.size() < count) {
            Spot spot = queue.poll();
            if (occupied.stream().noneMatch(other -> tooClose(spot, other))) {
                chosen.add(spot);
                occupied.add(spot);
            }
            for (int[] side : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                for (int step : new int[]{0, 1, -1}) {
                    var next = new Spot(spot.x + side[0], spot.y + step, spot.z + side[1]);
                    if (Math.abs(next.x - origin.x) > RADIUS || Math.abs(next.z - origin.z) > RADIUS
                            || Math.abs(next.y - origin.y) > 3) continue;
                    if (seen.contains(next) || !standable.test(next)) continue;
                    seen.add(next);
                    queue.add(next);
                    break;
                }
            }
        }
        return chosen;
    }

    private static boolean tooClose(Spot a, Spot b) {
        return Math.abs(a.x - b.x) < 2 && Math.abs(a.z - b.z) < 2 && Math.abs(a.y - b.y) < 3;
    }
}
