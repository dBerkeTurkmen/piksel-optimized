package com.pikselblok.pikselagent.reflex;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.pikselblok.pikselagent.pathfinding.PathCell;
import com.pikselblok.pikselagent.pathfinding.PathWorld;
import com.pikselblok.pikselagent.reflex.HazardPlanner.Hazard;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class HazardPlannerTest {
    private static final int MINIMUM_Y = -64;
    private static final int MAX_FALL = 3;
    // Yaw 0 walks toward +Z, so the player at z 0.5 steps into column z = 1 and then z = 2.
    private static final float SOUTH = 0f;

    /** Flat stone up to y = 0, air above; single cells can be replaced. */
    private static final class Grid implements PathWorld {
        private final Map<String, PathCell> overrides = new HashMap<>();

        Grid set(int x, int y, int z, PathCell cell) {
            overrides.put(x + "," + y + "," + z, cell);
            return this;
        }

        Grid carveColumn(int x, int z, int fromY, int toY) {
            for (int y = toY; y <= fromY; y++) {
                set(x, y, z, PathCell.OPEN);
            }
            return this;
        }

        @Override
        public PathCell cellAt(int x, int y, int z) {
            PathCell override = overrides.get(x + "," + y + "," + z);
            if (override != null) {
                return override;
            }
            return y <= 0 ? PathCell.SUPPORT : PathCell.OPEN;
        }
    }

    private static Hazard hazardAhead(Grid grid, boolean checkFalls) {
        return HazardPlanner.nextStepHazard(grid, MINIMUM_Y, 0.5, 1.0, 0.5, SOUTH, MAX_FALL, checkFalls);
    }

    @Test
    void flatGroundIsSafe() {
        assertNull(hazardAhead(new Grid(), true));
    }

    @Test
    void lavaOnTheFloorOfTheNextColumnStops() {
        Grid grid = new Grid().set(0, 0, 1, PathCell.LAVA);
        Hazard hazard = hazardAhead(grid, true);
        assertNotNull(hazard);
        assertEquals(HazardPlanner.Kind.LAVA, hazard.kind());
    }

    @Test
    void lavaTwoColumnsAheadStopsBeforeSprintMomentumCarriesIn() {
        Grid grid = new Grid().set(0, 0, 2, PathCell.LAVA);
        assertNotNull(hazardAhead(grid, true));
    }

    @Test
    void fireAtFeetLevelStopsEvenWhenDropsAreNotChecked() {
        Grid grid = new Grid().set(0, 1, 1, PathCell.DANGER);
        Hazard hazard = hazardAhead(grid, false);
        assertNotNull(hazard);
        assertEquals(HazardPlanner.Kind.DANGEROUS_BLOCK, hazard.kind());
    }

    @Test
    void dropOfExactlyTheAllowedHeightIsWalkedOff() {
        // The next column is open down to y = -2, so the feet land 3 blocks lower.
        Grid grid = new Grid().carveColumn(0, 1, 0, -2);
        assertNull(hazardAhead(grid, true));
    }

    @Test
    void dropOneBlockDeeperThanAllowedStops() {
        Grid grid = new Grid().carveColumn(0, 1, 0, -3);
        Hazard hazard = hazardAhead(grid, true);
        assertNotNull(hazard);
        assertEquals(HazardPlanner.Kind.FALL, hazard.kind());
    }

    @Test
    void dropsAreIgnoredWhileJumpingOrSneaking() {
        Grid grid = new Grid().carveColumn(0, 1, 0, -10);
        assertNull(hazardAhead(grid, false));
    }

    @Test
    void waterAtTheBottomOfADropIsASafeLanding() {
        Grid grid = new Grid().carveColumn(0, 1, 0, -10).set(0, -1, 1, PathCell.WATER);
        assertNull(hazardAhead(grid, true));
    }

    @Test
    void lavaAtTheBottomOfAShortDropStops() {
        Grid grid = new Grid().carveColumn(0, 1, 0, -1).set(0, -2, 1, PathCell.LAVA);
        Hazard hazard = hazardAhead(grid, true);
        assertNotNull(hazard);
        assertEquals(HazardPlanner.Kind.LAVA, hazard.kind());
    }

    @Test
    void bottomlessColumnAtTheWorldFloorIsTheVoid() {
        PathWorld grid = (x, y, z) -> z == 1 ? PathCell.OPEN : y <= 0 ? PathCell.SUPPORT : PathCell.OPEN;
        Hazard hazard = HazardPlanner.nextStepHazard(grid, -2, 0.5, 1.0, 0.5, SOUTH, 100, true);
        assertNotNull(hazard);
        assertEquals(HazardPlanner.Kind.VOID, hazard.kind());
    }

    @Test
    void aWallAheadIsNotAHazardEvenWithLavaBehindIt() {
        Grid grid = new Grid().set(0, 1, 1, PathCell.SUPPORT).set(0, 0, 1, PathCell.LAVA);
        assertNull(hazardAhead(grid, true));
    }

    @Test
    void facingWestLooksAtTheColumnToTheNegativeX() {
        Grid grid = new Grid().set(-1, 0, 0, PathCell.LAVA);
        assertNotNull(HazardPlanner.nextStepHazard(grid, MINIMUM_Y, 0.5, 1.0, 0.5, 90f, MAX_FALL, true));
        assertNull(HazardPlanner.nextStepHazard(grid, MINIMUM_Y, 0.5, 1.0, 0.5, -90f, MAX_FALL, true));
    }
}
