package com.pikselblok.pikselagent.construction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class PlanTransformTest {
    @Test
    void clockwiseQuarterTurnMovesNorthToEast() {
        PlanTransform turn = PlanTransform.of(90, PlanTransform.Mirroring.NONE);
        // A block one north of the origin (z = -1) ends up one east (x = +1), as facing=north rotates to east.
        assertEquals(1, turn.x(0, -1));
        assertEquals(0, turn.z(0, -1));
        // East goes south.
        assertEquals(0, turn.x(1, 0));
        assertEquals(1, turn.z(1, 0));
    }

    @Test
    void halfAndThreeQuarterTurns() {
        PlanTransform half = PlanTransform.of(180, PlanTransform.Mirroring.NONE);
        assertEquals(-2, half.x(2, 3));
        assertEquals(-3, half.z(2, 3));
        PlanTransform counter = PlanTransform.of(270, PlanTransform.Mirroring.NONE);
        assertEquals(3, counter.x(2, 3));
        assertEquals(-2, counter.z(2, 3));
        assertEquals(PlanTransform.of(-90, PlanTransform.Mirroring.NONE), counter);
    }

    @Test
    void mirrorComesBeforeRotation() {
        PlanTransform leftRight = PlanTransform.of(0, PlanTransform.Mirroring.LEFT_RIGHT);
        assertEquals(2, leftRight.x(2, 3));
        assertEquals(-3, leftRight.z(2, 3));
        PlanTransform frontBackThenTurn = PlanTransform.of(90, PlanTransform.Mirroring.FRONT_BACK);
        // Mirror x: (2,3) -> (-2,3); then clockwise: (-z, x) = (-3, -2).
        assertEquals(-3, frontBackThenTurn.x(2, 3));
        assertEquals(-2, frontBackThenTurn.z(2, 3));
    }

    @Test
    void rejectsOddAngles() {
        assertThrows(IllegalArgumentException.class, () -> PlanTransform.of(45, PlanTransform.Mirroring.NONE));
        assertThrows(IllegalArgumentException.class, () -> PlanTransform.Mirroring.parse("diagonal"));
    }
}
