package com.pikselblok.pikselagent.motion;

import java.util.random.RandomGenerator;

/** Rotation math for human-like aiming. Pure: no Minecraft types, so it is unit tested. */
public final class AimMath {
    private AimMath() {}

    /** Wraps to [-180, 180). */
    public static double wrapDegrees(double degrees) {
        double wrapped = degrees % 360.0;
        if (wrapped >= 180.0) {
            wrapped -= 360.0;
        }
        if (wrapped < -180.0) {
            wrapped += 360.0;
        }
        return wrapped;
    }

    public static double clampPitch(double pitch) {
        return Math.max(-90.0, Math.min(90.0, pitch));
    }

    /** Direction from an eye to a point {@code (dx, dy, dz)} away, in Minecraft's yaw/pitch convention. */
    public static AimRotation rotationTowards(double dx, double dy, double dz) {
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        return new AimRotation(Math.toDegrees(Math.atan2(-dx, dz)), Math.toDegrees(-Math.atan2(dy, horizontal)));
    }

    /** Cubic ease-in-out: slow start, fast middle, slow stop, like a wrist turning a mouse. */
    public static double easeInOut(double progress) {
        double t = Math.max(0.0, Math.min(1.0, progress));
        return t < 0.5 ? 4.0 * t * t * t : 1.0 - Math.pow(-2.0 * t + 2.0, 3.0) / 2.0;
    }

    /**
     * Ease-in-out that passes the target by {@code overshoot} (a fraction of the turn) at 80% of the time and settles
     * back on it at the end, the small correction a hand makes after a fast flick.
     */
    public static double easeInOutWithOvershoot(double progress, double overshoot) {
        if (overshoot <= 0.0) {
            return easeInOut(progress);
        }
        double t = Math.max(0.0, Math.min(1.0, progress));
        double peakAt = 0.8;
        if (t <= peakAt) {
            return easeInOut(t / peakAt) * (1.0 + overshoot);
        }
        return 1.0 + overshoot - overshoot * easeInOut((t - peakAt) / (1.0 - peakAt));
    }

    /** Degrees between two rotations, treating yaw and pitch as a flat plane (good enough for small angles). */
    public static double angularDistance(AimRotation from, AimRotation to) {
        return Math.hypot(wrapDegrees(to.yaw() - from.yaw()), to.pitch() - from.pitch());
    }

    /**
     * Moves from {@code current} toward {@code desired} by at most {@code maxDegrees}. Yaw stays continuous with
     * {@code current} (it may be outside [-180, 180), as the game's own yaw is), so a turn never spins the long way.
     */
    public static AimRotation stepToward(AimRotation current, AimRotation desired, double maxDegrees) {
        double yawDelta = wrapDegrees(desired.yaw() - current.yaw());
        double pitchDelta = desired.pitch() - current.pitch();
        double length = Math.hypot(yawDelta, pitchDelta);
        if (length <= maxDegrees || length == 0.0) {
            return new AimRotation(current.yaw() + yawDelta, clampPitch(desired.pitch()));
        }
        double scale = maxDegrees / length;
        return new AimRotation(current.yaw() + yawDelta * scale, clampPitch(current.pitch() + pitchDelta * scale));
    }

    /**
     * One tick of following a moving aim point: covers {@code gain} of the remaining error, capped at
     * {@code maxDegreesPerTick}, plus a little hand tremor of up to {@code jitterDegrees} that stops close to the
     * point so a locked aim does not shake off a small target.
     */
    public static AimRotation trackStep(AimRotation current, AimRotation target, double gain, double maxDegreesPerTick,
            double jitterDegrees, RandomGenerator random) {
        double error = angularDistance(current, target);
        AimRotation stepped = stepToward(current, target, Math.min(maxDegreesPerTick, Math.max(error * gain, 0.5)));
        if (jitterDegrees <= 0.0 || error < 2.0) {
            return stepped;
        }
        double tremor = Math.min(jitterDegrees, error * 0.1);
        return new AimRotation(stepped.yaw() + tremor * random.nextGaussian(),
                clampPitch(stepped.pitch() + tremor * random.nextGaussian()));
    }
}
