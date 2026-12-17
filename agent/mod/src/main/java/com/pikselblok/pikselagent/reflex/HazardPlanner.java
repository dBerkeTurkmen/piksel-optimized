package com.pikselblok.pikselagent.reflex;

import com.pikselblok.pikselagent.pathfinding.PathCell;
import com.pikselblok.pikselagent.pathfinding.PathWorld;
import org.jspecify.annotations.Nullable;

/** Looks at the blocks a walking player is about to enter and names the first deadly one. No Minecraft types. */
final class HazardPlanner {
    /** Centre distances ahead of the player that are probed; the second covers the braking distance of a sprint. */
    private static final double[] LOOKAHEAD_BLOCKS = {0.7, 1.5};
    private static final double FEET_ROUNDING = 0.001;

    private HazardPlanner() {}

    enum Kind {
        LAVA,
        DANGEROUS_BLOCK,
        FALL,
        VOID
    }

    record Hazard(Kind kind, int x, int y, int z) {
        String describe() {
            return switch (kind) {
                case LAVA -> "lava";
                case DANGEROUS_BLOCK -> "fire or a damaging block";
                case FALL -> "a fall of more than the allowed height";
                case VOID -> "the void";
            } + " at " + x + " " + y + " " + z;
        }
    }

    /**
     * @param yawDegrees Minecraft yaw: 0 faces +Z (south), 90 faces -X (west)
     * @param checkFalls false while jumping, sneaking or airborne: lava and fire are still checked, drops are not
     */
    static @Nullable Hazard nextStepHazard(
            PathWorld world, int minimumY, double x, double feetY, double z, float yawDegrees, int maxFallBlocks, boolean checkFalls) {
        double yawRadians = Math.toRadians(yawDegrees);
        double directionX = -Math.sin(yawRadians);
        double directionZ = Math.cos(yawRadians);
        int ownX = (int) Math.floor(x);
        int ownZ = (int) Math.floor(z);
        int feetBlockY = (int) Math.floor(feetY + FEET_ROUNDING);
        for (double distance : LOOKAHEAD_BLOCKS) {
            int columnX = (int) Math.floor(x + directionX * distance);
            int columnZ = (int) Math.floor(z + directionZ * distance);
            if (columnX == ownX && columnZ == ownZ) {
                continue;
            }
            Hazard hazard = scanColumn(world, minimumY, columnX, feetBlockY, columnZ, maxFallBlocks, checkFalls);
            if (hazard != null) {
                return hazard;
            }
        }
        return null;
    }

    private static @Nullable Hazard scanColumn(
            PathWorld world, int minimumY, int x, int feetBlockY, int z, int maxFallBlocks, boolean checkFalls) {
        for (int bodyLevel = 0; bodyLevel <= 1; bodyLevel++) {
            Hazard hazard = hazardOf(world.cellAt(x, feetBlockY + bodyLevel, z), x, feetBlockY + bodyLevel, z);
            if (hazard != null) {
                return hazard;
            }
        }
        PathCell atFeet = world.cellAt(x, feetBlockY, z);
        if (atFeet == PathCell.SUPPORT || atFeet == PathCell.BLOCKED || atFeet == PathCell.UNLOADED) {
            return null;
        }
        for (int depth = 1; depth <= maxFallBlocks + 1; depth++) {
            int y = feetBlockY - depth;
            if (y < minimumY) {
                return checkFalls ? new Hazard(Kind.VOID, x, y, z) : null;
            }
            PathCell cell = world.cellAt(x, y, z);
            Hazard hazard = hazardOf(cell, x, y, z);
            if (hazard != null) {
                return hazard;
            }
            if (cell == PathCell.SUPPORT || cell == PathCell.BLOCKED || cell == PathCell.WATER || cell == PathCell.UNLOADED) {
                return null;
            }
        }
        return checkFalls ? new Hazard(Kind.FALL, x, feetBlockY - maxFallBlocks - 1, z) : null;
    }

    private static @Nullable Hazard hazardOf(PathCell cell, int x, int y, int z) {
        return switch (cell) {
            case LAVA -> new Hazard(Kind.LAVA, x, y, z);
            case DANGER -> new Hazard(Kind.DANGEROUS_BLOCK, x, y, z);
            default -> null;
        };
    }
}
