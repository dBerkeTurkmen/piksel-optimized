package com.pikselblok.pikselagent.motion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pikselblok.pikselagent.motion.GlidePitchController.GlideCommand;
import com.pikselblok.pikselagent.motion.GlidePitchController.GlideInput;
import com.pikselblok.pikselagent.motion.GlidePitchController.Phase;
import org.junit.jupiter.api.Test;

class GlidePitchControllerTest {
    private final GlidePitchController controller = new GlidePitchController(20);

    @Test
    void cruisesNearlyLevelAtTheClearance() {
        GlideCommand command = controller.decide(new GlideInput(500, 20, 60, 1.2, false));
        assertEquals(Phase.CRUISE, command.phase());
        assertTrue(command.pitch() > 0 && command.pitch() < 10, "pitch " + command.pitch());
        assertFalse(command.boost());
    }

    @Test
    void climbsWhenLowAndFast() {
        GlideCommand command = controller.decide(new GlideInput(500, 8, 30, 1.5, false));
        assertTrue(command.pitch() < 0, "nose should go up, pitch " + command.pitch());
    }

    @Test
    void doesNotClimbWhileSlow() {
        GlideCommand command = controller.decide(new GlideInput(500, 8, 30, 0.6, false));
        assertTrue(command.pitch() >= 0, "climbing while slow stalls, pitch " + command.pitch());
    }

    @Test
    void divesToRecoverFromAStall() {
        GlideCommand command = controller.decide(new GlideInput(500, 40, 80, 0.2, false));
        assertEquals(Phase.DIVE_FOR_SPEED, command.phase());
        assertTrue(command.pitch() >= 25);
    }

    @Test
    void losesHeightWhenFarAboveTheClearance() {
        GlideCommand command = controller.decide(new GlideInput(500, 70, 120, 1.2, false));
        assertEquals(30, command.pitch(), 1e-9);
    }

    @Test
    void boostsUpwardWhenLowWithRockets() {
        GlideCommand command = controller.decide(new GlideInput(500, 5, 10, 1.0, true));
        assertTrue(command.boost());
        assertEquals(-30, command.pitch(), 1e-9);
    }

    @Test
    void approachesAlongTheSlopeToTheLandingPoint() {
        GlideCommand command = controller.decide(new GlideInput(20, 15, 15, 1.0, false));
        assertEquals(Phase.APPROACH, command.phase());
        assertEquals(Math.toDegrees(Math.atan2(15, 20)), command.pitch(), 1e-9);
    }

    @Test
    void flaresJustAboveTheGround() {
        GlideCommand command = controller.decide(new GlideInput(5, 2, 2, 0.9, false));
        assertEquals(Phase.FLARE, command.phase());
        assertTrue(command.pitch() < 0);
    }

    @Test
    void approachStartsFartherOutWhenHigh() {
        GlideCommand command = controller.decide(new GlideInput(100, 40, 40, 1.0, false));
        assertEquals(Phase.APPROACH, command.phase());
    }
}
