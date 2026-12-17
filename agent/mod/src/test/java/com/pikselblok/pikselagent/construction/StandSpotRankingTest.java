package com.pikselblok.pikselagent.construction;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class StandSpotRankingTest {
    private static final StandSpotRanking.Footprint FOOTPRINT = new StandSpotRanking.Footprint(0, 0, 4, 4);

    @Test
    void neverOverlapsTheTargetCellAndStaysInReach() {
        List<StandSpotRanking.Spot> spots = StandSpotRanking.rank(2, 1, 2, 10.5, 1, 10.5, 4.5, FOOTPRINT, 500);
        assertFalse(spots.isEmpty());
        for (StandSpotRanking.Spot spot : spots) {
            boolean sameLayers = spot.y() == 1 || spot.y() == 0;
            assertFalse(sameLayers && Math.abs(spot.x() - 2) <= 1 && Math.abs(spot.z() - 2) <= 1, spot.toString());
            double dx = spot.x() - 2;
            double dz = spot.z() - 2;
            double dy = spot.y() + StandSpotRanking.EYE_HEIGHT - 1.5;
            assertTrue(Math.sqrt(dx * dx + dy * dy + dz * dz) <= 4.5);
        }
    }

    @Test
    void prefersSpotsOutsideTheFootprintTowardsThePlayer() {
        StandSpotRanking.Spot best = StandSpotRanking.rank(2, 1, 2, 10.5, 1, 10.5, 4.5, FOOTPRINT, 1).getFirst();
        assertFalse(FOOTPRINT.contains(best.x(), best.z()), best.toString());
        assertTrue(best.x() >= 3 && best.z() >= 3, best.toString());
    }
}
