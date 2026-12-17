package com.pikselblok.pikselagent.motion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class SmoothAimPlanTest {
    private static SmoothAimPlan plan(AimRotation start, AimRotation target, int ticks, double overshoot,
            double jitter, double cap) {
        return new SmoothAimPlan(start, target, ticks, overshoot, jitter, cap, new SplittableRandom(42));
    }

    private static int runToEnd(SmoothAimPlan plan) {
        int ticks = 0;
        while (!plan.isFinished()) {
            plan.next();
            ticks++;
            if (ticks > 10_000) {
                throw new AssertionError("plan never finished");
            }
        }
        return ticks;
    }

    @Test
    void endsExactlyOnTargetAfterTheDuration() {
        SmoothAimPlan plan = plan(new AimRotation(0, 0), new AimRotation(90, 20), 10, 0, 0, 180);
        assertEquals(10, runToEnd(plan));
        assertEquals(90, plan.current().yaw(), 1e-9);
        assertEquals(20, plan.current().pitch(), 1e-9);
    }

    @Test
    void progressIsMonotonicAndEasedWithoutOvershoot() {
        SmoothAimPlan plan = plan(new AimRotation(0, 0), new AimRotation(100, 0), 10, 0, 0, 180);
        double firstStep = plan.next().yaw();
        double previousYaw = firstStep;
        double largestStep = firstStep;
        for (int tick = 2; tick <= 10; tick++) {
            double yaw = plan.next().yaw();
            assertTrue(yaw >= previousYaw, "yaw went back at tick " + tick);
            largestStep = Math.max(largestStep, yaw - previousYaw);
            previousYaw = yaw;
        }
        assertTrue(firstStep < largestStep / 2, "the turn should start slowly");
    }

    @Test
    void capStretchesTheTurn() {
        SmoothAimPlan plan = plan(new AimRotation(0, 0), new AimRotation(180 - 1e-6, 0), 2, 0, 0, 10);
        AimRotation previous = plan.current();
        int ticks = 0;
        while (!plan.isFinished()) {
            AimRotation next = plan.next();
            assertTrue(AimMath.angularDistance(previous, next) <= 10 + 1e-9);
            previous = next;
            ticks++;
        }
        assertTrue(ticks >= 18);
    }

    @Test
    void turnsTheShortWayAcrossTheSeam() {
        SmoothAimPlan plan = plan(new AimRotation(175, 0), new AimRotation(-175, 0), 4, 0, 0, 180);
        runToEnd(plan);
        assertEquals(185, plan.current().yaw(), 1e-9);
    }

    @Test
    void overshootGoesPastThenSettles() {
        SmoothAimPlan plan = plan(new AimRotation(0, 0), new AimRotation(100, 0), 20, 0.1, 0, 180);
        double furthest = 0;
        while (!plan.isFinished()) {
            furthest = Math.max(furthest, plan.next().yaw());
        }
        assertTrue(furthest > 105, "expected an overshoot, got " + furthest);
        assertEquals(100, plan.current().yaw(), 1e-9);
    }

    @Test
    void jitterFadesOutAndStillLandsOnTarget() {
        SmoothAimPlan plan = plan(new AimRotation(0, 0), new AimRotation(60, 10), 15, 0, 3, 180);
        runToEnd(plan);
        assertEquals(60, plan.current().yaw(), 1e-9);
        assertEquals(10, plan.current().pitch(), 1e-9);
    }

    @Test
    void retargetBendsThePathWithoutAJump() {
        SmoothAimPlan plan = plan(new AimRotation(0, 0), new AimRotation(90, 0), 10, 0, 0, 30);
        for (int tick = 0; tick < 5; tick++) {
            plan.next();
        }
        AimRotation before = plan.current();
        plan.retarget(new AimRotation(80, 10));
        AimRotation after = plan.next();
        assertTrue(AimMath.angularDistance(before, after) <= 30);
        assertFalse(plan.isFinished());
        runToEnd(plan);
        assertEquals(80, plan.current().yaw(), 1e-9);
        assertEquals(10, plan.current().pitch(), 1e-9);
    }
}
