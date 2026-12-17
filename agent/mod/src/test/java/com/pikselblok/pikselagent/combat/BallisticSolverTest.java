package com.pikselblok.pikselagent.combat;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BallisticSolverTest {
    /** Closest approach of a full 3D arrow simulation (game order: move, drag, gravity) to a moving target. */
    private static double missDistance(BallisticSolver.Solution solution, double targetX, double targetY,
            double targetZ, double velocityX, double velocityY, double velocityZ, double speed) {
        double yaw = Math.toRadians(solution.yaw());
        double pitch = Math.toRadians(solution.pitch());
        double arrowVelocityX = -Math.sin(yaw) * Math.cos(pitch) * speed;
        double arrowVelocityY = -Math.sin(pitch) * speed;
        double arrowVelocityZ = Math.cos(yaw) * Math.cos(pitch) * speed;
        double x = 0;
        double y = 0;
        double z = 0;
        double best = Double.MAX_VALUE;
        for (int tick = 1; tick <= 200; tick++) {
            // Sample along the step: a 3-blocks-per-tick arrow skips over a small target between ticks.
            for (int sample = 1; sample <= 10; sample++) {
                double fraction = sample / 10.0;
                double time = tick - 1 + fraction;
                double gapX = x + arrowVelocityX * fraction - (targetX + velocityX * time);
                double gapY = y + arrowVelocityY * fraction - (targetY + velocityY * time);
                double gapZ = z + arrowVelocityZ * fraction - (targetZ + velocityZ * time);
                best = Math.min(best, Math.sqrt(gapX * gapX + gapY * gapY + gapZ * gapZ));
            }
            x += arrowVelocityX;
            y += arrowVelocityY;
            z += arrowVelocityZ;
            arrowVelocityX *= 0.99;
            arrowVelocityY = arrowVelocityY * 0.99 - 0.05;
            arrowVelocityZ *= 0.99;
        }
        return best;
    }

    @Test
    void hitsAStillTargetAtRange() {
        BallisticSolver.Solution solution = BallisticSolver.solve(10, 0, 30, 0, 0, 0, 0, 0, 0, 3.0);
        assertNotNull(solution);
        assertTrue(solution.pitch() < 0, "a level 31-block shot must aim a little up");
        assertTrue(missDistance(solution, 10, 0, 30, 0, 0, 0, 3.0) < 0.2);
    }

    @Test
    void hitsATargetBelowAndAbove() {
        BallisticSolver.Solution below = BallisticSolver.solve(0, -12, 20, 0, 0, 0, 0, 0, 0, 3.0);
        BallisticSolver.Solution above = BallisticSolver.solve(-15, 8, 5, 0, 0, 0, 0, 0, 0, 3.0);
        assertNotNull(below);
        assertNotNull(above);
        assertTrue(missDistance(below, 0, -12, 20, 0, 0, 0, 3.0) < 0.2);
        assertTrue(missDistance(above, -15, 8, 5, 0, 0, 0, 3.0) < 0.2);
    }

    @Test
    void leadsAMovingTarget() {
        double velocityX = 0.25;
        BallisticSolver.Solution solution = BallisticSolver.solve(0, 0, 40, velocityX, 0, 0, 0, 0, 0, 3.0);
        assertNotNull(solution);
        assertTrue(solution.aimX() > 2, "must aim ahead of a target moving +x");
        assertTrue(missDistance(solution, 0, 0, 40, velocityX, 0, 0, 3.0) < 0.3);
    }

    @Test
    void refusesTargetsOutOfRange() {
        assertNull(BallisticSolver.solve(0, 0, 400, 0, 0, 0, 0, 0, 0, 3.0));
        assertNull(BallisticSolver.solve(0, 0, 40, 0, 0, 0, 0, 0, 0, 0.3));
    }
}
