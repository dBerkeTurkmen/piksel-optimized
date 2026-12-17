package com.pikselblok.pikselagent.motion;

import java.util.random.RandomGenerator;

/**
 * A timed turn from a start rotation to a target over a number of ticks along an eased curve, with optional overshoot
 * and fading jitter, never faster than a degrees-per-tick cap (a capped turn simply takes longer). The target may move
 * ({@link #retarget}) without a jump in the path. Pure and stateful: call {@link #next} once per tick.
 */
public final class SmoothAimPlan {
    private final AimRotation start;
    private final int durationTicks;
    private final double overshoot;
    private final double jitterDegrees;
    private final double maxDegreesPerTick;
    private final RandomGenerator random;
    private AimRotation target;
    private AimRotation current;
    private int ticksElapsed;

    public SmoothAimPlan(AimRotation start, AimRotation target, int durationTicks, double overshoot,
            double jitterDegrees, double maxDegreesPerTick, RandomGenerator random) {
        if (durationTicks < 1) {
            throw new IllegalArgumentException("durationTicks must be at least 1");
        }
        if (maxDegreesPerTick <= 0.0) {
            throw new IllegalArgumentException("maxDegreesPerTick must be above 0");
        }
        this.start = start;
        this.target = new AimRotation(target.yaw(), AimMath.clampPitch(target.pitch()));
        this.durationTicks = durationTicks;
        this.overshoot = overshoot;
        this.jitterDegrees = jitterDegrees;
        this.maxDegreesPerTick = maxDegreesPerTick;
        this.random = random;
        this.current = start;
    }

    public void retarget(AimRotation newTarget) {
        target = new AimRotation(newTarget.yaw(), AimMath.clampPitch(newTarget.pitch()));
    }

    /** Advances one tick and returns the rotation to apply. */
    public AimRotation next() {
        ticksElapsed++;
        double progressInTime = Math.min(1.0, ticksElapsed / (double) durationTicks);
        double progress = AimMath.easeInOutWithOvershoot(progressInTime, overshoot);
        // Measured from the start, so a retarget bends the remaining path instead of restarting the curve.
        double yawDelta = AimMath.wrapDegrees(target.yaw() - start.yaw());
        double pitchDelta = target.pitch() - start.pitch();
        double jitterScale = jitterDegrees * (1.0 - progressInTime);
        double desiredYaw = start.yaw() + yawDelta * progress + jitterScale * random.nextGaussian();
        double desiredPitch = start.pitch() + pitchDelta * progress + jitterScale * random.nextGaussian();
        current = AimMath.stepToward(current, new AimRotation(desiredYaw, desiredPitch), maxDegreesPerTick);
        return current;
    }

    public boolean isFinished() {
        return ticksElapsed >= durationTicks && remainingDegrees() < 0.01;
    }

    public double remainingDegrees() {
        return AimMath.angularDistance(current, target);
    }

    public AimRotation current() {
        return current;
    }

    public AimRotation target() {
        return target;
    }

    public int ticksElapsed() {
        return ticksElapsed;
    }

    public int durationTicks() {
        return durationTicks;
    }
}
