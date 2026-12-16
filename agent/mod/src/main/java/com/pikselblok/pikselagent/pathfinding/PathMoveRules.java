package com.pikselblok.pikselagent.pathfinding;

/**
 * Which moves the body can make from a feet block, and what each costs (1.0 = one block walked). Ideas for the cell
 * model and move costs were borrowed from denfry/mcpfabric (MIT, https://github.com/denfry/mcpfabric, NavPlanner).
 * Digging, pillaring, ladders and doors are left out on purpose: the executor only presses keys a walking player would.
 */
final class PathMoveRules {
    static final double DIAGONAL_COST = Math.sqrt(2);
    static final double STEP_UP_COST = 2.0;
    static final double DROP_BASE_COST = 1.0;
    static final double DROP_COST_PER_BLOCK = 0.6;
    /** Three blocks is the highest fall without damage, so any lag or server tweak makes it the riskiest drop. */
    static final double THREE_BLOCK_DROP_EXTRA_COST = 1.5;
    static final double SURFACE_SWIM_FACTOR = 2.5;
    static final double SUBMERGED_SWIM_FACTOR = 5.0;
    static final double SWIM_VERTICAL_COST = 2.5;
    static final double HAZARD_NEIGHBOUR_COST = 4.0;
    /** Cheapest cost per block of height change (a drop), so the goal estimate stays a lower bound. */
    static final double CHEAPEST_VERTICAL_COST_PER_BLOCK = DROP_COST_PER_BLOCK;
    static final int MAX_DROP_ONTO_GROUND = 3;
    static final int MAX_DROP_INTO_WATER = 12;

    private static final int[][] HORIZONTAL_DIRECTIONS = {
        {1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}
    };
    private static final int[][] CARDINAL_DIRECTIONS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    @FunctionalInterface
    interface NeighbourSink {
        void accept(int x, int y, int z, PathMove move, double cost);
    }

    private final PathWorld world;

    PathMoveRules(PathWorld world) {
        this.world = world;
    }

    /** Feet and head fit and the body is held: support below, or the feet are in water. */
    boolean canStandAt(int x, int y, int z) {
        PathCell feet = world.cellAt(x, y, z);
        if (!feet.isPassable() || !world.cellAt(x, y + 1, z).isPassable()) {
            return false;
        }
        return feet == PathCell.WATER || world.cellAt(x, y - 1, z).isSupport();
    }

    void forEachNeighbour(int x, int y, int z, NeighbourSink sink) {
        PathCell feet = world.cellAt(x, y, z);
        boolean canJump = feet == PathCell.WATER || world.cellAt(x, y - 1, z).isSupport();
        boolean headroomForJump = world.cellAt(x, y + 2, z).isPassable();
        for (int[] direction : HORIZONTAL_DIRECTIONS) {
            int nextX = x + direction[0];
            int nextZ = z + direction[1];
            boolean diagonal = direction[0] != 0 && direction[1] != 0;
            // Both side cells must hold the body too: the hitbox brushes them, so no cutting past walls, edges or magma.
            if (diagonal && !(canStandAt(x + direction[0], y, z) && canStandAt(x, y, z + direction[1]))) {
                continue;
            }
            if (canStandAt(nextX, y, nextZ)) {
                sink.accept(nextX, y, nextZ, flatMove(nextX, y, nextZ), flatCost(nextX, y, nextZ, diagonal));
            }
        }
        for (int[] direction : CARDINAL_DIRECTIONS) {
            int nextX = x + direction[0];
            int nextZ = z + direction[1];
            if (canStandAt(nextX, y, nextZ)) {
                continue;
            }
            if (canJump && headroomForJump && world.cellAt(nextX, y, nextZ).isSupport()
                    && canStandAt(nextX, y + 1, nextZ)) {
                sink.accept(nextX, y + 1, nextZ, PathMove.STEP_UP, STEP_UP_COST + hazardCost(nextX, y + 1, nextZ));
            } else {
                addDrop(nextX, y, nextZ, sink);
            }
        }
        if (feet == PathCell.WATER) {
            if (world.cellAt(x, y + 1, z) == PathCell.WATER && canStandAt(x, y + 1, z)) {
                sink.accept(x, y + 1, z, PathMove.SWIM, SWIM_VERTICAL_COST);
            }
            if (world.cellAt(x, y - 1, z) == PathCell.WATER && canStandAt(x, y - 1, z)) {
                sink.accept(x, y - 1, z, PathMove.SWIM, SWIM_VERTICAL_COST);
            }
        }
    }

    /** Walk off the edge into the open column at (x, z) and land on the first cell that holds the body. */
    private void addDrop(int x, int y, int z, NeighbourSink sink) {
        if (!bodyFits(x, y, z) || world.cellAt(x, y, z) == PathCell.WATER) {
            return;
        }
        for (int depth = 1; depth <= MAX_DROP_INTO_WATER; depth++) {
            int landingY = y - depth;
            PathCell landing = world.cellAt(x, landingY, z);
            if (!landing.isPassable()) {
                return;
            }
            if (canStandAt(x, landingY, z)) {
                if (landing != PathCell.WATER && depth > MAX_DROP_ONTO_GROUND) {
                    return;
                }
                double cost = DROP_BASE_COST + DROP_COST_PER_BLOCK * depth
                        + (landing != PathCell.WATER && depth == MAX_DROP_ONTO_GROUND ? THREE_BLOCK_DROP_EXTRA_COST : 0)
                        + hazardCost(x, landingY, z);
                sink.accept(x, landingY, z, PathMove.DROP, cost);
                return;
            }
        }
    }

    private boolean bodyFits(int x, int y, int z) {
        return world.cellAt(x, y, z).isPassable() && world.cellAt(x, y + 1, z).isPassable();
    }

    private PathMove flatMove(int x, int y, int z) {
        return world.cellAt(x, y, z) == PathCell.WATER ? PathMove.SWIM : PathMove.WALK;
    }

    private double flatCost(int x, int y, int z, boolean diagonal) {
        double distance = diagonal ? DIAGONAL_COST : 1.0;
        if (world.cellAt(x, y, z) == PathCell.WATER) {
            distance *= world.cellAt(x, y + 1, z) == PathCell.WATER ? SUBMERGED_SWIM_FACTOR : SURFACE_SWIM_FACTOR;
        }
        return distance + hazardCost(x, y, z);
    }

    /** Fire or cactus beside the body, or lava beside or under the floor: a small misstep would hurt. */
    private double hazardCost(int x, int y, int z) {
        for (int[] direction : CARDINAL_DIRECTIONS) {
            int sideX = x + direction[0];
            int sideZ = z + direction[1];
            if (world.cellAt(sideX, y, sideZ).isHazard()
                    || world.cellAt(sideX, y + 1, sideZ).isHazard()
                    || world.cellAt(sideX, y - 1, sideZ) == PathCell.LAVA) {
                return HAZARD_NEIGHBOUR_COST;
            }
        }
        return world.cellAt(x, y - 1, z) == PathCell.LAVA ? HAZARD_NEIGHBOUR_COST : 0;
    }
}
