package com.pikselblok.pikselagent.pathfinding;

/**
 * Target block and how close counts as arrived. Distances are between block coordinates (feet block of the body), so
 * tolerance 0 means exactly that block. Without a target y only horizontal distance counts.
 */
public record PathGoal(int x, int y, boolean hasY, int z, double tolerance) {
    public PathGoal {
        if (tolerance < 0 || tolerance > 64) {
            throw new IllegalArgumentException("tolerance must be 0-64 blocks");
        }
    }

    public double distanceFrom(int fromX, int fromY, int fromZ) {
        double deltaX = fromX - x;
        double deltaZ = fromZ - z;
        double deltaY = hasY ? fromY - y : 0;
        return Math.sqrt(deltaX * deltaX + deltaY * deltaY + deltaZ * deltaZ);
    }

    public boolean isReachedAt(int fromX, int fromY, int fromZ) {
        return distanceFrom(fromX, fromY, fromZ) <= tolerance + 1e-9;
    }

    /** Lower bound of the remaining move cost: octile walking distance plus the cheapest vertical cost per block. */
    double estimateCost(int fromX, int fromY, int fromZ) {
        int deltaX = Math.abs(fromX - x);
        int deltaZ = Math.abs(fromZ - z);
        int longer = Math.max(deltaX, deltaZ);
        int shorter = Math.min(deltaX, deltaZ);
        double horizontal = (longer - shorter) + PathMoveRules.DIAGONAL_COST * shorter;
        double vertical = hasY ? PathMoveRules.CHEAPEST_VERTICAL_COST_PER_BLOCK * Math.abs(fromY - y) : 0;
        return Math.max(0, horizontal + vertical - tolerance);
    }
}
