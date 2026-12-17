package com.pikselblok.pikselagent.motion;

/** Key decisions for steering a vehicle toward a point. Pure, unit tested. */
public final class RideSteering {
    public record RideKeys(boolean forward, boolean back, boolean left, boolean right) {}

    /** Horse jump charge state: ticks the jump key has been held, ticks until the next jump may start. */
    public record JumpCharge(int chargeTicks, int cooldownTicks, boolean holdJump) {
        public static final JumpCharge IDLE = new JumpCharge(0, 0, false);
    }

    /** Held this long, the game's jump scale is about 0.9 (it peaks at 10 ticks and decays after), enough for fences. */
    static final int JUMP_CHARGE_TICKS = 10;
    static final int JUMP_COOLDOWN_TICKS = 15;
    /** Boats keep turning after the key is let go; steer on where the heading will be this many ticks ahead. */
    static final double BOAT_TURN_LOOKAHEAD_TICKS = 6.0;
    static final double BOAT_TURN_DEADBAND_DEGREES = 3.0;
    static final double BOAT_FORWARD_MAX_ERROR_DEGREES = 50.0;
    /** A boat gliding at v blocks per tick needs roughly this many ticks of v to stop. */
    static final double BOAT_COAST_TICKS = 12.0;
    static final double MOUNT_FORWARD_MAX_ERROR_DEGREES = 60.0;

    private RideSteering() {}

    /**
     * Boats turn with the left/right keys and ignore where the rider looks.
     *
     * @param headingError desired yaw minus boat yaw, wrapped to [-180, 180)
     * @param turnRate boat yaw change in the last tick (degrees)
     */
    public static RideKeys boatKeys(double headingError, double turnRate, double distance, double speed,
            double tolerance) {
        double predictedError = headingError - turnRate * BOAT_TURN_LOOKAHEAD_TICKS;
        boolean right = predictedError > BOAT_TURN_DEADBAND_DEGREES;
        boolean left = predictedError < -BOAT_TURN_DEADBAND_DEGREES;
        boolean coastWillReach = distance <= tolerance + speed * BOAT_COAST_TICKS;
        boolean forward = Math.abs(headingError) < BOAT_FORWARD_MAX_ERROR_DEGREES && !coastWillReach;
        boolean back = distance <= tolerance + 1.0 && speed > 0.15;
        return new RideKeys(forward, back, left, right);
    }

    /** Horses, camels, pigs and striders go where the rider looks; only forward is needed. */
    public static RideKeys lookSteeredKeys(double yawError, double distance, double tolerance) {
        boolean forward = Math.abs(yawError) < MOUNT_FORWARD_MAX_ERROR_DEGREES && distance > tolerance;
        return new RideKeys(forward, false, false, false);
    }

    /**
     * One tick of the horse jump: when blocked on the ground, hold jump {@link #JUMP_CHARGE_TICKS} ticks, then let go
     * (the game jumps on release), then wait out a cooldown.
     */
    public static JumpCharge nextJumpCharge(JumpCharge current, boolean blockedAhead, boolean vehicleOnGround) {
        if (current.chargeTicks() > 0) {
            if (current.chargeTicks() >= JUMP_CHARGE_TICKS) {
                return new JumpCharge(0, JUMP_COOLDOWN_TICKS, false);
            }
            return new JumpCharge(current.chargeTicks() + 1, 0, true);
        }
        if (current.cooldownTicks() > 0) {
            return new JumpCharge(0, current.cooldownTicks() - 1, false);
        }
        if (blockedAhead && vehicleOnGround) {
            return new JumpCharge(1, 0, true);
        }
        return JumpCharge.IDLE;
    }
}
