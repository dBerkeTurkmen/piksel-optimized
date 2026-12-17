package com.pikselblok.pikselagent.motion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class AimMathTest {
    private static final double EPSILON = 1e-9;

    @Test
    void wrapsIntoHalfOpenRange() {
        assertEquals(0, AimMath.wrapDegrees(360), EPSILON);
        assertEquals(-180, AimMath.wrapDegrees(180), EPSILON);
        assertEquals(-90, AimMath.wrapDegrees(270), EPSILON);
        assertEquals(170, AimMath.wrapDegrees(-190), EPSILON);
    }

    @Test
    void rotationFollowsMinecraftConvention() {
        assertEquals(0, AimMath.rotationTowards(0, 0, 5).yaw(), EPSILON);
        assertEquals(90, AimMath.rotationTowards(-5, 0, 0).yaw(), EPSILON);
        assertEquals(-90, AimMath.rotationTowards(5, 0, 0).yaw(), EPSILON);
        assertEquals(-45, AimMath.rotationTowards(0, 5, 5).pitch(), EPSILON);
        assertEquals(90, AimMath.rotationTowards(0, -5, 0).pitch(), EPSILON);
    }

    @Test
    void easingStartsAndEndsSlowly() {
        assertEquals(0, AimMath.easeInOut(0), EPSILON);
        assertEquals(0.5, AimMath.easeInOut(0.5), EPSILON);
        assertEquals(1, AimMath.easeInOut(1), EPSILON);
        assertTrue(AimMath.easeInOut(0.1) < 0.1);
        assertTrue(AimMath.easeInOut(0.9) > 0.9);
    }

    @Test
    void overshootPassesTheTargetAndSettles() {
        assertEquals(1.1, AimMath.easeInOutWithOvershoot(0.8, 0.1), EPSILON);
        assertEquals(1.0, AimMath.easeInOutWithOvershoot(1.0, 0.1), EPSILON);
        assertEquals(AimMath.easeInOut(0.3), AimMath.easeInOutWithOvershoot(0.3, 0), EPSILON);
    }

    @Test
    void stepTakesTheShortWayAcrossTheSeam() {
        AimRotation stepped = AimMath.stepToward(new AimRotation(170, 0), new AimRotation(-170, 0), 5);
        assertEquals(175, stepped.yaw(), EPSILON);
        AimRotation arrived = AimMath.stepToward(new AimRotation(170, 0), new AimRotation(-170, 0), 50);
        assertEquals(190, arrived.yaw(), EPSILON);
    }

    @Test
    void stepIsCappedOnTheCombinedAngle() {
        AimRotation stepped = AimMath.stepToward(new AimRotation(0, 0), new AimRotation(30, 40), 10);
        assertEquals(6, stepped.yaw(), EPSILON);
        assertEquals(8, stepped.pitch(), EPSILON);
    }

    @Test
    void trackingConvergesOnAStillTarget() {
        SplittableRandom random = new SplittableRandom(7);
        AimRotation aim = new AimRotation(0, 0);
        AimRotation target = new AimRotation(120, -30);
        for (int tick = 0; tick < 40; tick++) {
            aim = AimMath.trackStep(aim, target, 0.5, 30, 0.4, random);
        }
        assertTrue(AimMath.angularDistance(aim, target) < 0.01);
    }
}
