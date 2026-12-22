package com.dwurdy.straja.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.dwurdy.straja.domain.model.StandingSpots.Spot;
import java.util.List;
import org.junit.jupiter.api.Test;

class StandingSpotsTest {
    private static final Spot ORIGIN = new Spot(0, 64, 0);

    @Test
    void fiveOfficialsOnOpenGroundStandApart() {
        var spots = StandingSpots.around(ORIGIN, 5, List.of(), s -> s.y() == 64);
        assertEquals(5, spots.size());
        for (int i = 0; i < 5; i++) {
            for (int j = -1; j < i; j++) {
                Spot a = spots.get(i), b = j < 0 ? ORIGIN : spots.get(j);
                assertTrue(Math.abs(a.x() - b.x()) >= 2 || Math.abs(a.z() - b.z()) >= 2, a + " " + b);
            }
        }
    }

    @Test
    void nobodyIsPlacedBehindAWall() {
        // a room of 5 by 5 blocks; the ground outside is free too
        var spots = StandingSpots.around(ORIGIN, 20, List.of(new Spot(2, 64, 2)),
                s -> s.y() == 64 && Math.abs(s.x()) != 3 && Math.abs(s.z()) != 3);
        assertTrue(spots.size() >= 4, spots.toString());
        for (Spot s : spots) {
            assertTrue(Math.abs(s.x()) < 3 && Math.abs(s.z()) < 3, s.toString());
            assertTrue(!s.equals(new Spot(2, 64, 2)), "the spot is taken");
        }
    }
}
