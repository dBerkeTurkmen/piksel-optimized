package com.pikselblok.pikselagent.pathfinding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class PathSearchTest {
    private static final int RADIUS = 30;

    private static PathPlan plan(PathWorld world, int startX, int startY, int startZ, PathGoal goal) {
        return new PathSearch(world, startX, startY, startZ, goal, 100_000, 5_000).runToCompletion();
    }

    private static PathGoal exactly(int x, int y, int z) {
        return new PathGoal(x, y, true, z, 0);
    }

    private static boolean contains(PathPlan plan, int x, int y, int z, PathMove move) {
        return plan.nodes().contains(new PathNode(x, y, z, move));
    }

    @Test
    void walksStraightOnFlatGround() {
        PathPlan plan = plan(new FakePathWorld(RADIUS), 0, 1, 0, exactly(10, 1, 0));

        assertTrue(plan.reachesGoal());
        assertEquals(10, plan.nodes().size());
        assertTrue(plan.nodes().stream().allMatch(node -> node.move() == PathMove.WALK && node.y() == 1));
        assertEquals(new PathNode(10, 1, 0, PathMove.WALK), plan.nodes().getLast());
        assertEquals("reached", plan.outcome());
    }

    @Test
    void walksDiagonallyInOpenSpace() {
        PathPlan plan = plan(new FakePathWorld(RADIUS), 0, 1, 0, exactly(5, 1, 5));

        assertTrue(plan.reachesGoal());
        assertEquals(5, plan.nodes().size());
    }

    @Test
    void neverCutsACornerBetweenTwoWalls() {
        FakePathWorld world = new FakePathWorld(RADIUS)
                .fill(1, 1, 0, 1, 2, 0, PathCell.SUPPORT)
                .fill(0, 1, 1, 0, 2, 1, PathCell.SUPPORT);

        PathPlan plan = plan(world, 0, 1, 0, exactly(1, 1, 1));

        assertTrue(plan.reachesGoal());
        assertTrue(plan.nodes().size() > 1, "must go around, not squeeze diagonally between the walls");
    }

    @Test
    void detoursThroughTheGapInAWall() {
        FakePathWorld world = new FakePathWorld(RADIUS)
                .fill(5, 1, -RADIUS, 5, 3, RADIUS, PathCell.SUPPORT)
                .fill(5, 1, 8, 5, 2, 8, PathCell.OPEN);

        PathPlan plan = plan(world, 0, 1, 0, exactly(10, 1, 0));

        assertTrue(plan.reachesGoal());
        assertTrue(plan.nodes().stream().anyMatch(node -> node.x() == 5 && node.z() == 8));
    }

    @Test
    void jumpsOneBlockUp() {
        FakePathWorld world = new FakePathWorld(RADIUS).fill(3, 1, -RADIUS, RADIUS, 1, RADIUS, PathCell.SUPPORT);

        PathPlan plan = plan(world, 0, 1, 0, exactly(6, 2, 0));

        assertTrue(plan.reachesGoal());
        assertTrue(contains(plan, 3, 2, 0, PathMove.STEP_UP));
    }

    @Test
    void cannotJumpTwoBlocksUp() {
        FakePathWorld world = new FakePathWorld(RADIUS).fill(3, 1, -RADIUS, RADIUS, 2, RADIUS, PathCell.SUPPORT);

        PathPlan plan = plan(world, 0, 1, 0, exactly(6, 3, 0));

        assertFalse(plan.reachesGoal());
        assertEquals("exhausted", plan.outcome());
    }

    @Test
    void cannotJumpWithoutHeadroom() {
        FakePathWorld world = new FakePathWorld(RADIUS)
                .fill(3, 1, -RADIUS, RADIUS, 1, RADIUS, PathCell.SUPPORT)
                .fill(-RADIUS, 3, -RADIUS, 2, 3, RADIUS, PathCell.SUPPORT);

        PathPlan plan = plan(world, 0, 1, 0, exactly(6, 2, 0));

        assertFalse(plan.reachesGoal());
    }

    @Test
    void dropsUpToThreeBlocks() {
        FakePathWorld world = new FakePathWorld(RADIUS).fill(-RADIUS, 1, -RADIUS, 0, 3, RADIUS, PathCell.SUPPORT);

        PathPlan plan = plan(world, 0, 4, 0, exactly(5, 1, 0));

        assertTrue(plan.reachesGoal());
        assertTrue(contains(plan, 1, 1, 0, PathMove.DROP));
    }

    @Test
    void refusesFourBlockDropOntoGroundButTakesItIntoWater() {
        FakePathWorld world = new FakePathWorld(RADIUS).fill(-RADIUS, 1, -RADIUS, 0, 4, RADIUS, PathCell.SUPPORT);

        assertFalse(plan(world, 0, 5, 0, exactly(5, 1, 0)).reachesGoal());

        world.fill(1, 1, 0, 2, 1, 0, PathCell.WATER);
        PathPlan plan = plan(world, 0, 5, 0, exactly(5, 1, 0));

        assertTrue(plan.reachesGoal());
        assertTrue(contains(plan, 1, 1, 0, PathMove.DROP));
    }

    @Test
    void swimsAcrossAMoat() {
        FakePathWorld world = new FakePathWorld(RADIUS).fill(3, 0, -RADIUS, 5, 0, RADIUS, PathCell.WATER);

        PathPlan plan = plan(world, 0, 1, 0, exactly(8, 1, 0));

        assertTrue(plan.reachesGoal());
        assertTrue(plan.nodes().stream().anyMatch(node -> node.move() == PathMove.SWIM));
        assertTrue(plan.nodes().stream().anyMatch(node -> node.move() == PathMove.STEP_UP && node.x() == 6));
    }

    @Test
    void prefersABridgeOverSwimming() {
        FakePathWorld world = new FakePathWorld(RADIUS)
                .fill(3, 0, -RADIUS, 5, 0, RADIUS, PathCell.WATER)
                .fill(3, 0, 2, 5, 0, 2, PathCell.SUPPORT);

        PathPlan plan = plan(world, 0, 1, 0, exactly(8, 1, 0));

        assertTrue(plan.reachesGoal());
        assertTrue(plan.nodes().stream().noneMatch(node -> node.move() == PathMove.SWIM));
    }

    @Test
    void neverEntersLavaAndCrossesOnlyByTheBridge() {
        FakePathWorld world = new FakePathWorld(RADIUS).fill(3, 0, -RADIUS, 5, 0, RADIUS, PathCell.LAVA);

        assertFalse(plan(world, 0, 1, 0, exactly(8, 1, 0)).reachesGoal());

        world.fill(3, 0, 0, 5, 0, 0, PathCell.SUPPORT);
        PathPlan plan = plan(world, 0, 1, 0, exactly(8, 1, 0));

        assertTrue(plan.reachesGoal());
        assertTrue(plan.nodes().stream().filter(node -> node.x() >= 3 && node.x() <= 5).allMatch(node -> node.z() == 0));
    }

    @Test
    void neverStandsOnDangerOrUnstandableBlocks() {
        FakePathWorld world = new FakePathWorld(RADIUS)
                .fill(3, 0, -RADIUS, 3, 0, RADIUS, PathCell.DANGER)
                .fill(4, 0, -RADIUS, 4, 0, RADIUS, PathCell.BLOCKED);

        assertFalse(plan(world, 0, 1, 0, exactly(8, 1, 0)).reachesGoal());

        world.set(3, 0, 6, PathCell.SUPPORT).set(4, 0, 6, PathCell.SUPPORT);
        PathPlan plan = plan(world, 0, 1, 0, exactly(8, 1, 0));

        assertTrue(plan.reachesGoal());
        assertTrue(plan.nodes().stream().filter(node -> node.x() == 3 || node.x() == 4).allMatch(node -> node.z() == 6));
    }

    @Test
    void returnsPartialPathTowardUnloadedTarget() {
        PathPlan plan = plan(new FakePathWorld(20), 0, 1, 0, exactly(100, 1, 0));

        assertFalse(plan.reachesGoal());
        assertEquals("exhausted", plan.outcome());
        assertEquals(new PathNode(20, 1, 0, PathMove.WALK), plan.nodes().getLast());
        assertEquals(80.0, plan.endDistanceToGoal(), 1e-9);
    }

    @Test
    void stopsAtNodeLimitWithPartialPath() {
        PathPlan plan = new PathSearch(new FakePathWorld(500), 0, 1, 0, exactly(400, 1, 300), 50, 5_000)
                .runToCompletion();

        assertFalse(plan.reachesGoal());
        assertEquals("node_limit", plan.outcome());
        assertFalse(plan.nodes().isEmpty());
        assertTrue(plan.endDistanceToGoal() < 500);
    }

    @Test
    void returnsEmptyPlanWhenWalledIn() {
        FakePathWorld world = new FakePathWorld(RADIUS)
                .fill(-1, 1, -1, 1, 3, 1, PathCell.SUPPORT)
                .fill(0, 1, 0, 0, 2, 0, PathCell.OPEN);

        PathPlan plan = plan(world, 0, 1, 0, exactly(8, 1, 0));

        assertFalse(plan.reachesGoal());
        assertTrue(plan.nodes().isEmpty());
        assertEquals("exhausted", plan.outcome());
    }

    @Test
    void stopsNextToASolidTargetWithinTolerance() {
        FakePathWorld world = new FakePathWorld(RADIUS).fill(6, 1, 0, 6, 2, 0, PathCell.SUPPORT);

        PathPlan plan = plan(world, 0, 1, 0, new PathGoal(6, 1, true, 0, 1.0));

        assertTrue(plan.reachesGoal());
        PathNode end = plan.nodes().getLast();
        assertEquals(1.0, Math.hypot(end.x() - 6, end.z()), 1e-9);
    }

    @Test
    void ignoresHeightWhenTargetHasNoY() {
        FakePathWorld world = new FakePathWorld(RADIUS).fill(3, 1, -RADIUS, RADIUS, 1, RADIUS, PathCell.SUPPORT);

        PathPlan plan = plan(world, 0, 1, 0, new PathGoal(6, 0, false, 0, 0));

        assertTrue(plan.reachesGoal());
        assertEquals(new PathNode(6, 2, 0, PathMove.WALK), plan.nodes().getLast());
    }

    @Test
    void alreadyAtGoalGivesEmptyReachedPlan() {
        PathPlan plan = plan(new FakePathWorld(RADIUS), 0, 1, 0, new PathGoal(1, 1, true, 0, 1.5));

        assertTrue(plan.reachesGoal());
        assertEquals(List.of(), plan.nodes());
    }

    @Test
    void measuresLengthAlongThePath() {
        PathPlan plan = plan(new FakePathWorld(RADIUS), 0, 1, 0, exactly(3, 1, 4));

        assertEquals(3 * Math.sqrt(2) + 1, plan.lengthBlocks(), 1e-9);
    }
}
