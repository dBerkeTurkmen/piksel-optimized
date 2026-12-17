package com.pikselblok.pikselagent.motion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pikselblok.pikselagent.motion.RideSteering.JumpCharge;
import com.pikselblok.pikselagent.motion.RideSteering.RideKeys;
import org.junit.jupiter.api.Test;

class RideSteeringTest {
    @Test
    void boatTurnsTowardTheTargetAndRowsWhenRoughlyAligned() {
        RideKeys right = RideSteering.boatKeys(30, 0, 50, 0.2, 2);
        assertTrue(right.right());
        assertFalse(right.left());
        assertTrue(right.forward());
        RideKeys left = RideSteering.boatKeys(-90, 0, 50, 0.2, 2);
        assertTrue(left.left());
        assertFalse(left.forward(), "should turn on the spot before rowing");
    }

    @Test
    void boatStopsTurningEarlyWhileStillRotating() {
        RideKeys keys = RideSteering.boatKeys(10, 3, 50, 0.3, 2);
        assertFalse(keys.right(), "momentum will carry the turn");
        assertTrue(keys.left(), "counter-steer against the overshoot");
    }

    @Test
    void boatCoastsAndBrakesIntoTheTarget() {
        RideKeys coasting = RideSteering.boatKeys(0, 0, 6, 0.5, 2);
        assertFalse(coasting.forward());
        RideKeys braking = RideSteering.boatKeys(0, 0, 2.5, 0.4, 2);
        assertTrue(braking.back());
    }

    @Test
    void lookSteeredMountsOnlyNeedForwardWhenFacing() {
        assertTrue(RideSteering.lookSteeredKeys(10, 20, 2).forward());
        assertFalse(RideSteering.lookSteeredKeys(90, 20, 2).forward());
        assertFalse(RideSteering.lookSteeredKeys(0, 1, 2).forward());
    }

    @Test
    void horseJumpChargesThenReleasesThenCoolsDown() {
        JumpCharge charge = RideSteering.nextJumpCharge(JumpCharge.IDLE, true, true);
        int heldTicks = 0;
        while (charge.holdJump()) {
            heldTicks++;
            charge = RideSteering.nextJumpCharge(charge, true, false);
        }
        assertEquals(RideSteering.JUMP_CHARGE_TICKS, heldTicks);
        assertEquals(RideSteering.JUMP_COOLDOWN_TICKS, charge.cooldownTicks());
        for (int tick = 0; tick < RideSteering.JUMP_COOLDOWN_TICKS; tick++) {
            charge = RideSteering.nextJumpCharge(charge, true, true);
            assertFalse(charge.holdJump());
        }
        assertTrue(RideSteering.nextJumpCharge(charge, true, true).holdJump());
    }

    @Test
    void horseDoesNotJumpInTheAirOrWhenFree() {
        assertFalse(RideSteering.nextJumpCharge(JumpCharge.IDLE, true, false).holdJump());
        assertFalse(RideSteering.nextJumpCharge(JumpCharge.IDLE, false, true).holdJump());
    }
}
