package com.pikselblok.pikselagent.motion;

/**
 * Chooses the elytra pitch each tick. Nose down trades height for speed, nose up trades speed for height, so the
 * controller cruises at a clearance above the terrain, dives when too slow, glides down a straight slope to the
 * landing point when close, and flares (nose up) just above the ground to bleed speed. Pure, unit tested.
 */
public final class GlidePitchController {
    public enum Phase {
        CRUISE,
        DIVE_FOR_SPEED,
        APPROACH,
        FLARE
    }

    /**
     * @param horizontalDistance blocks to the landing point, horizontally
     * @param altitudeAboveTerrain blocks between the feet and the highest terrain below and just ahead
     * @param heightAboveLanding feet y minus the landing y
     * @param speed blocks per tick (3D)
     * @param boostReady a firework can be used now (in the hotbar, allowed, not boosted very recently)
     */
    public record GlideInput(double horizontalDistance, double altitudeAboveTerrain, double heightAboveLanding,
            double speed, boolean boostReady) {}

    /** {@code pitch} in Minecraft degrees (negative = nose up). */
    public record GlideCommand(double pitch, boolean boost, Phase phase) {}

    static final double STALL_SPEED = 0.35;
    static final double SLOW_SPEED = 0.8;
    static final double FLARE_ALTITUDE = 3.0;
    static final double MIN_APPROACH_DISTANCE = 24.0;
    /** A safe elytra glide sinks about one block per eight forward; steeper approaches lose height faster. */
    static final double APPROACH_SLOPE_RATIO = 3.0;

    private final double cruiseClearance;

    public GlidePitchController(double cruiseClearance) {
        this.cruiseClearance = cruiseClearance;
    }

    public GlideCommand decide(GlideInput input) {
        double approachDistance = Math.max(MIN_APPROACH_DISTANCE, input.heightAboveLanding() * APPROACH_SLOPE_RATIO);
        if (input.horizontalDistance() < approachDistance) {
            if (input.altitudeAboveTerrain() < FLARE_ALTITUDE) {
                return new GlideCommand(-25.0, false, Phase.FLARE);
            }
            double slopePitch = Math.toDegrees(Math.atan2(input.heightAboveLanding(), input.horizontalDistance()));
            // Too low to glide there (shallower than about 1:8): stay level-ish and boost if we can.
            boolean tooLow = input.heightAboveLanding() < input.horizontalDistance() / 8.0;
            return new GlideCommand(clamp(slopePitch, tooLow ? -5.0 : 5.0, 45.0), tooLow && input.boostReady(),
                    Phase.APPROACH);
        }
        if (input.speed() < STALL_SPEED && input.altitudeAboveTerrain() > 6.0 && !input.boostReady()) {
            return new GlideCommand(30.0, false, Phase.DIVE_FOR_SPEED);
        }
        double altitudeError = input.altitudeAboveTerrain() - cruiseClearance;
        double pitch = clamp(altitudeError * 1.0 + 4.0, -25.0, 30.0);
        if (input.speed() < SLOW_SPEED && !input.boostReady()) {
            // Climbing while slow stalls the glide: hold the nose level until speed returns.
            pitch = Math.max(pitch, 0.0);
        }
        boolean boost = input.boostReady()
                && (input.altitudeAboveTerrain() < cruiseClearance - 4.0 || input.speed() < SLOW_SPEED);
        if (boost) {
            // A rocket pulls along the look direction: point it upward when below the cruise height.
            pitch = input.altitudeAboveTerrain() < cruiseClearance ? -30.0 : Math.min(pitch, 0.0);
        }
        return new GlideCommand(pitch, boost, Phase.CRUISE);
    }

    public double cruiseClearance() {
        return cruiseClearance;
    }

    private static double clamp(double value, double minimum, double maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }
}
