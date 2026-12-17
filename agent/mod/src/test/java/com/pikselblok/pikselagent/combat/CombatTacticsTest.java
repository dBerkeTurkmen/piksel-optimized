package com.pikselblok.pikselagent.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class CombatTacticsTest {
    @Test
    void attacksOnlyAtFullStrengthOnTargetInReachAndNotBlocking() {
        assertTrue(CombatTactics.shouldAttack(0.95f, true, true, false));
        assertFalse(CombatTactics.shouldAttack(0.5f, true, true, false));
        assertFalse(CombatTactics.shouldAttack(1f, false, true, false));
        assertFalse(CombatTactics.shouldAttack(1f, true, false, false));
        assertFalse(CombatTactics.shouldAttack(1f, true, true, true));
    }

    @Test
    void shieldGoesUpDuringTheCooldownOnlyWhenWantedAndClose() {
        assertTrue(CombatTactics.shouldRaiseShield(true, true, 0.2f, 3, 3));
        assertFalse(CombatTactics.shouldRaiseShield(true, true, 0.7f, 3, 3));
        assertFalse(CombatTactics.shouldRaiseShield(false, true, 0.2f, 3, 3));
        assertFalse(CombatTactics.shouldRaiseShield(true, false, 0.2f, 3, 3));
        assertFalse(CombatTactics.shouldRaiseShield(true, true, 0.2f, 10, 3));
    }

    @Test
    void sprintsInFromAfarAndHoldsDistanceUpClose() {
        CombatTactics.Movement far = CombatTactics.melee(8, 3, 0, false, 0, false, true);
        assertTrue(far.forward() && far.sprint());
        CombatTactics.Movement close = CombatTactics.melee(2.1, 3, 0, false, 0, false, true);
        assertFalse(close.forward() || close.back());
        CombatTactics.Movement tooClose = CombatTactics.melee(0.8, 3, 0, false, 0, false, true);
        assertTrue(tooClose.back());
    }

    @Test
    void sprintResetLetsGoOfForwardAndSprint() {
        CombatTactics.Movement movement = CombatTactics.melee(5, 3, 0, false, 0, true, true);
        assertFalse(movement.forward() || movement.sprint());
    }

    @Test
    void lowHealthBacksOffWhileStillStrafing() {
        CombatTactics.Movement movement = CombatTactics.melee(2, 3, 0, true, -1, false, true);
        assertTrue(movement.back() && movement.left());
        assertFalse(movement.forward() || movement.sprint());
    }

    @Test
    void archeryHoldsItsRange() {
        assertTrue(CombatTactics.archery(25, 0, false, 0).forward());
        assertTrue(CombatTactics.archery(8, 0, false, 0).back());
        CombatTactics.Movement inRange = CombatTactics.archery(15, 0, false, 1);
        assertFalse(inRange.forward() || inRange.back());
        assertTrue(inRange.right());
    }

    @Test
    void strafeSwitchesSidesAfterItsDuration() {
        assertEquals(1, CombatTactics.nextStrafeSign(0, 0, 20));
        assertEquals(1, CombatTactics.nextStrafeSign(1, 10, 20));
        assertEquals(-1, CombatTactics.nextStrafeSign(1, 20, 20));
        SplittableRandom random = new SplittableRandom(3);
        for (int draw = 0; draw < 100; draw++) {
            int duration = CombatTactics.randomStrafeDuration(random);
            assertTrue(duration >= CombatTactics.MIN_STRAFE_TICKS && duration <= CombatTactics.MAX_STRAFE_TICKS);
        }
    }
}
