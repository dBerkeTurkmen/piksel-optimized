package com.pikselblok.pikselagent.combat;

import java.util.random.RandomGenerator;

/** Per-tick fighting decisions: when to swing, block, close in, back off and strafe. Pure, unit tested. */
public final class CombatTactics {
    public record Movement(boolean forward, boolean back, boolean left, boolean right, boolean sprint) {}

    /** A hit at this attack strength does about full damage and counts as a full-strength (sprint/crit) hit. */
    static final float FULL_STRENGTH = 0.9f;
    /** Lower the shield this early: a blocking player cannot attack, and lowering takes a tick to register. */
    static final float LOWER_SHIELD_AT_STRENGTH = 0.6f;
    static final double DISTANCE_SLACK = 0.4;
    static final int MIN_STRAFE_TICKS = 15;
    static final int MAX_STRAFE_TICKS = 35;

    private CombatTactics() {}

    public static boolean shouldAttack(float attackStrength, boolean crosshairOnTarget, boolean inReach,
            boolean usingItem) {
        return attackStrength >= FULL_STRENGTH && crosshairOnTarget && inReach && !usingItem;
    }

    public static boolean shouldRaiseShield(boolean hasShield, boolean enabled, float attackStrength, double distance,
            double reach) {
        return hasShield && enabled && attackStrength < LOWER_SHIELD_AT_STRENGTH && distance < reach + 3.0;
    }

    /**
     * Melee footwork: hold {@code keepDistance} (or 70% of reach when 0), sprint in from afar, back off at low health,
     * strafe sideways when asked. During a sprint reset (W-tap) forward and sprint are let go for a tick or two so the
     * next hit starts a fresh sprint and deals sprint knockback.
     */
    public static Movement melee(double distance, double reach, double keepDistance, boolean lowHealth,
            int strafeSign, boolean sprintResetActive, boolean facingTarget) {
        double wanted = keepDistance > 0 ? keepDistance : reach * 0.7;
        boolean left = strafeSign < 0;
        boolean right = strafeSign > 0;
        if (lowHealth) {
            return new Movement(false, true, left, right, false);
        }
        boolean forward = distance > wanted + DISTANCE_SLACK && facingTarget && !sprintResetActive;
        boolean back = distance < wanted - DISTANCE_SLACK - 0.2;
        boolean sprint = forward && distance > wanted + 1.5;
        return new Movement(forward, back, left, right, sprint);
    }

    /** Bow footwork: hold a firing distance (default 15), never sprint, back off at low health. */
    public static Movement archery(double distance, double keepDistance, boolean lowHealth, int strafeSign) {
        double wanted = keepDistance > 0 ? keepDistance : 15.0;
        boolean left = strafeSign < 0;
        boolean right = strafeSign > 0;
        boolean forward = !lowHealth && distance > wanted + 3.0;
        boolean back = lowHealth || distance < wanted - 3.0;
        return new Movement(forward, back, left, right, false);
    }

    /** Strafe direction for the next tick: keeps the side for 15-35 ticks, then switches, like circling a mob. */
    public static int nextStrafeSign(int currentSign, int ticksOnThisSide, int ticksBeforeSwitch) {
        if (currentSign == 0) {
            return 1;
        }
        return ticksOnThisSide >= ticksBeforeSwitch ? -currentSign : currentSign;
    }

    public static int randomStrafeDuration(RandomGenerator random) {
        return MIN_STRAFE_TICKS + random.nextInt(MAX_STRAFE_TICKS - MIN_STRAFE_TICKS + 1);
    }
}
