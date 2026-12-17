package com.pikselblok.pikselagent.combat;

import com.pikselblok.pikselagent.motion.AimMath;
import org.jspecify.annotations.Nullable;

/**
 * Aims an arrow at a moving target: simulates the game's arrow physics (each tick: move, then velocity x0.99, then
 * 0.05 gravity) to find the low-arc pitch that crosses the target's horizontal distance at its height, and leads the
 * target by where it will be after that flight time. Ignores the shooter's sideways drift and the bow's small random
 * spread. Pure, unit tested.
 */
public final class BallisticSolver {
    public static final double FULL_DRAW_ARROW_SPEED = 3.0;
    static final double GRAVITY = 0.05;
    static final double DRAG = 0.99;
    static final int MAX_FLIGHT_TICKS = 200;
    private static final int LEAD_ITERATIONS = 8;
    private static final int BISECTION_STEPS = 40;

    /** Minecraft yaw/pitch to shoot with, flight time in ticks, and the aim point relative to the arrow spawn. */
    public record Solution(double yaw, double pitch, double flightTicks, double aimX, double aimY, double aimZ) {}

    private BallisticSolver() {}

    /**
     * @param dx target minus arrow spawn (eye y - 0.1), blocks; likewise dy, dz
     * @param targetVelocityX target velocity in blocks per tick; likewise Y, Z
     * @param shooterVelocityX the shooter's velocity, which the arrow inherits (pass Y = 0 when on the ground)
     * @return null when the target is out of range at this arrow speed
     */
    public static @Nullable Solution solve(double dx, double dy, double dz, double targetVelocityX,
            double targetVelocityY, double targetVelocityZ, double shooterVelocityX, double shooterVelocityY,
            double shooterVelocityZ, double arrowSpeed) {
        double flightTicks = Math.hypot(dx, dz) / arrowSpeed;
        Solution solution = null;
        for (int iteration = 0; iteration < LEAD_ITERATIONS; iteration++) {
            double aimX = dx + targetVelocityX * flightTicks;
            double aimY = dy + targetVelocityY * flightTicks;
            double aimZ = dz + targetVelocityZ * flightTicks;
            double horizontal = Math.hypot(aimX, aimZ);
            double shooterAlongAim = horizontal < 1e-6
                    ? 0.0
                    : (shooterVelocityX * aimX + shooterVelocityZ * aimZ) / horizontal;
            double[] arc = elevationFor(horizontal, aimY, arrowSpeed, shooterAlongAim, shooterVelocityY);
            if (arc == null) {
                return null;
            }
            double yaw = AimMath.rotationTowards(aimX, 0, aimZ).yaw();
            solution = new Solution(yaw, -arc[0], arc[1], aimX, aimY, aimZ);
            if (Math.abs(arc[1] - flightTicks) < 0.05) {
                break;
            }
            flightTicks = arc[1];
        }
        return solution;
    }

    /** {elevation degrees (up positive), flight ticks} of the low arc through (horizontal, height); null if none. */
    static double @Nullable [] elevationFor(double horizontal, double height, double speed, double extraHorizontal,
            double extraVertical) {
        double peakElevation = -89.0;
        double peakHeight = Double.NEGATIVE_INFINITY;
        for (double elevation = -89.0; elevation <= 89.0; elevation += 1.0) {
            double crossingHeight = simulate(elevation, horizontal, speed, extraHorizontal, extraVertical)[0];
            if (crossingHeight > peakHeight) {
                peakHeight = crossingHeight;
                peakElevation = elevation;
            }
        }
        if (peakHeight < height) {
            return null;
        }
        double low = -89.0;
        double high = peakElevation;
        if (simulate(low, horizontal, speed, extraHorizontal, extraVertical)[0] >= height) {
            high = low;
        }
        for (int step = 0; step < BISECTION_STEPS && high - low > 1e-6; step++) {
            double middle = (low + high) / 2.0;
            if (simulate(middle, horizontal, speed, extraHorizontal, extraVertical)[0] < height) {
                low = middle;
            } else {
                high = middle;
            }
        }
        return new double[] {high, simulate(high, horizontal, speed, extraHorizontal, extraVertical)[1]};
    }

    /**
     * {height, fractional tick} where an arrow launched at {@code elevation} first reaches {@code horizontal} blocks;
     * height is negative infinity when it never gets there.
     */
    static double[] simulate(double elevation, double horizontal, double speed, double extraHorizontal,
            double extraVertical) {
        double radians = Math.toRadians(elevation);
        double velocityHorizontal = Math.cos(radians) * speed + extraHorizontal;
        double velocityVertical = Math.sin(radians) * speed + extraVertical;
        double x = 0.0;
        double y = 0.0;
        for (int tick = 1; tick <= MAX_FLIGHT_TICKS; tick++) {
            double nextX = x + velocityHorizontal;
            double nextY = y + velocityVertical;
            if (nextX >= horizontal) {
                double fraction = nextX == x ? 0.0 : (horizontal - x) / (nextX - x);
                return new double[] {y + fraction * (nextY - y), tick - 1 + fraction};
            }
            x = nextX;
            y = nextY;
            velocityHorizontal *= DRAG;
            velocityVertical = velocityVertical * DRAG - GRAVITY;
        }
        return new double[] {Double.NEGATIVE_INFINITY, Double.NaN};
    }
}
