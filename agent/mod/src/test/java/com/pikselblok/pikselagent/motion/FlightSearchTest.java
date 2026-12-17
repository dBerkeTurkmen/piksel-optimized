package com.pikselblok.pikselagent.motion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class FlightSearchTest {
    private static FlightPlan plan(FlightSpace space, int startX, int startY, int startZ, int goalX, int goalY,
            int goalZ, double tolerance) {
        return new FlightSearch(space, startX, startY, startZ, goalX, goalY, goalZ, tolerance, 200_000, 5_000)
                .runToCompletion();
    }

    /** Every block the feet pass through, expanding the collapsed straight runs again. */
    private static List<FlightWaypoint> expand(int startX, int startY, int startZ, FlightPlan plan) {
        List<FlightWaypoint> cells = new ArrayList<>();
        FlightWaypoint previous = new FlightWaypoint(startX, startY, startZ);
        for (FlightWaypoint waypoint : plan.waypoints()) {
            while (!previous.equals(waypoint)) {
                previous = new FlightWaypoint(previous.x() + Integer.signum(waypoint.x() - previous.x()),
                        previous.y() + Integer.signum(waypoint.y() - previous.y()),
                        previous.z() + Integer.signum(waypoint.z() - previous.z()));
                cells.add(previous);
            }
        }
        return cells;
    }

    private static boolean bodyFits(FlightSpace space, FlightWaypoint cell) {
        return space.isOpen(cell.x(), cell.y(), cell.z()) && space.isOpen(cell.x(), cell.y() + 1, cell.z());
    }

    @Test
    void fliesStraightThroughOpenAirAsOneLeg() {
        FakeFlightSpace space = new FakeFlightSpace(40);
        FlightPlan plan = plan(space, 0, 10, 0, 20, 10, 0, 0);

        assertTrue(plan.reachesGoal());
        assertEquals(List.of(new FlightWaypoint(20, 10, 0)), plan.waypoints());
        assertEquals("reached", plan.outcome());
    }

    @Test
    void climbsOverAWall() {
        FakeFlightSpace space = new FakeFlightSpace(30).fill(5, 1, -30, 5, 20, 30);
        FlightPlan plan = plan(space, 0, 2, 0, 10, 2, 0, 0);

        assertTrue(plan.reachesGoal());
        List<FlightWaypoint> cells = expand(0, 2, 0, plan);
        assertTrue(cells.stream().allMatch(cell -> bodyFits(space, cell)));
        assertTrue(cells.stream().anyMatch(cell -> cell.x() == 5 && cell.y() >= 21));
    }

    @Test
    void passesThroughATwoHighHoleWithoutCuttingCorners() {
        FakeFlightSpace space = new FakeFlightSpace(30).fill(5, 1, -30, 5, 59, 30).clear(5, 5, 0).clear(5, 6, 0);
        FlightPlan plan = plan(space, 0, 5, 3, 10, 5, -3, 0);

        assertTrue(plan.reachesGoal());
        List<FlightWaypoint> cells = expand(0, 5, 3, plan);
        assertTrue(cells.contains(new FlightWaypoint(5, 5, 0)));
        assertTrue(cells.stream().allMatch(cell -> bodyFits(space, cell)));
        FlightWaypoint previous = new FlightWaypoint(0, 5, 3);
        for (FlightWaypoint cell : cells) {
            // Diagonal steps through the wall plane would clip the hole's edges.
            if (cell.x() == 5 || previous.x() == 5) {
                assertEquals(0, cell.z() - previous.z(), "cut a corner at " + cell);
            }
            previous = cell;
        }
    }

    @Test
    void doesNotFitThroughAOneHighGap() {
        FakeFlightSpace space = new FakeFlightSpace(10).fill(5, 1, -10, 5, 59, 10).clear(5, 5, 0);
        FlightPlan plan = plan(space, 0, 5, 0, 8, 5, 0, 0);

        assertFalse(plan.reachesGoal());
        assertEquals("exhausted", plan.outcome());
        assertTrue(plan.endDistanceToGoal() > 3);
    }

    @Test
    void keepsAirBelowOnLongFlightsOverGround() {
        FakeFlightSpace space = new FakeFlightSpace(40);
        FlightPlan plan = plan(space, -30, 1, 0, 30, 1, 0, 0);

        List<FlightWaypoint> cells = expand(-30, 1, 0, plan);
        long cellsTouchingGround = cells.stream().filter(cell -> cell.y() == 1).count();
        assertTrue(cellsTouchingGround <= 3, "path hugged the ground for " + cellsTouchingGround + " blocks");
    }

    @Test
    void toleranceStopsShortOfTheGoal() {
        FlightPlan plan = plan(new FakeFlightSpace(40), 0, 10, 0, 20, 10, 0, 3);

        assertTrue(plan.reachesGoal());
        assertEquals(new FlightWaypoint(17, 10, 0), plan.waypoints().getLast());
    }

    @Test
    void nodeLimitReturnsTheClosestPartialPath() {
        FlightPlan plan = new FlightSearch(new FakeFlightSpace(40), 0, 10, 0, 35, 10, 0, 0, 10, 5_000)
                .runToCompletion();

        assertFalse(plan.reachesGoal());
        assertEquals("node_limit", plan.outcome());
        assertFalse(plan.waypoints().isEmpty());
    }

    @Test
    void collapsesOnlyStraightRuns() {
        List<FlightWaypoint> path = List.of(new FlightWaypoint(1, 0, 0), new FlightWaypoint(2, 0, 0),
                new FlightWaypoint(3, 1, 0), new FlightWaypoint(4, 2, 0), new FlightWaypoint(4, 3, 0));
        assertEquals(List.of(new FlightWaypoint(2, 0, 0), new FlightWaypoint(4, 2, 0), new FlightWaypoint(4, 3, 0)),
                FlightSearch.collapseStraightRuns(new FlightWaypoint(0, 0, 0), path));
    }
}
