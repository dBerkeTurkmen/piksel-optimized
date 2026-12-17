package com.pikselblok.pikselagent.construction;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Candidate feet cells to stand on while placing a block, best first. Only geometry: the builder then drops cells
 * that are not standable or are target cells of the plan, and lets /goto find the way.
 */
final class StandSpotRanking {
    record Spot(int x, int y, int z) {}

    /** Horizontal bounds of the plan; standing inside costs extra, since later blocks may wall the player in. */
    record Footprint(int minX, int minZ, int maxX, int maxZ) {
        boolean contains(int x, int z) {
            return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
        }
    }

    static final double EYE_HEIGHT = 1.5;
    private static final int HORIZONTAL_RADIUS = 5;
    private static final int FEET_BELOW_TARGET = 4;
    private static final int FEET_ABOVE_TARGET = 2;
    private static final double INSIDE_FOOTPRINT_PENALTY = 6.0;
    private static final double PREFERRED_DISTANCE = 2.5;

    private StandSpotRanking() {}

    /**
     * Cells from which the eye (feet + {@link #EYE_HEIGHT}, cell centre) is within {@code reach} of the target's
     * centre, excluding cells where the player's body would overlap the target cell, ranked by walking distance from
     * the player, a footprint penalty and closeness to a comfortable working distance.
     */
    static List<Spot> rank(int targetX, int targetY, int targetZ, double playerX, double playerY, double playerZ,
            double reach, Footprint footprint, int limit) {
        List<Spot> spots = new ArrayList<>();
        List<Double> scores = new ArrayList<>();
        for (int dx = -HORIZONTAL_RADIUS; dx <= HORIZONTAL_RADIUS; dx++) {
            for (int dz = -HORIZONTAL_RADIUS; dz <= HORIZONTAL_RADIUS; dz++) {
                for (int dy = -FEET_BELOW_TARGET; dy <= FEET_ABOVE_TARGET; dy++) {
                    int feetY = targetY + dy;
                    boolean bodyOverlapsTargetLayer = targetY >= feetY && targetY <= feetY + 1;
                    if (bodyOverlapsTargetLayer && Math.abs(dx) <= 1 && Math.abs(dz) <= 1) {
                        continue;
                    }
                    double eyeY = feetY + EYE_HEIGHT;
                    double distanceToTarget = Math.sqrt(dx * dx + dz * dz + square(eyeY - (targetY + 0.5)));
                    if (distanceToTarget > reach) {
                        continue;
                    }
                    int x = targetX + dx;
                    int z = targetZ + dz;
                    double walk = Math.sqrt(square(x + 0.5 - playerX) + square(z + 0.5 - playerZ))
                            + 2 * Math.abs(feetY - playerY);
                    double score = walk + Math.abs(distanceToTarget - PREFERRED_DISTANCE)
                            + (footprint.contains(x, z) ? INSIDE_FOOTPRINT_PENALTY : 0);
                    spots.add(new Spot(x, feetY, z));
                    scores.add(score);
                }
            }
        }
        List<Integer> indices = new ArrayList<>(spots.size());
        for (int index = 0; index < spots.size(); index++) {
            indices.add(index);
        }
        indices.sort(Comparator.comparingDouble(scores::get));
        return indices.stream().limit(limit).map(spots::get).toList();
    }

    private static double square(double value) {
        return value * value;
    }
}
