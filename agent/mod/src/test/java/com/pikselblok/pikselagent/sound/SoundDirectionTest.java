package com.pikselblok.pikselagent.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SoundDirectionTest {
    private static String direction(float playerYaw, double deltaX, double deltaZ) {
        return SoundDirection.label(SoundDirection.relativeYawDegrees(playerYaw, deltaX, deltaZ));
    }

    @Test
    void facingSouthWestIsRightAndEastIsLeft() {
        assertEquals("front", direction(0f, 0, 10));
        assertEquals("right", direction(0f, -10, 0));
        assertEquals("left", direction(0f, 10, 0));
        assertEquals("behind", direction(0f, 0, -10));
        assertEquals("behind-right", direction(0f, -10, -10));
        assertEquals("front-left", direction(0f, 10, 10));
    }

    @Test
    void followsPlayerYawIncludingUnwrappedValues() {
        assertEquals("front", direction(90f, -10, 0));
        assertEquals("left", direction(90f, 0, 10));
        assertEquals("front", direction(-270f, -10, 0));
        assertEquals("behind", direction(720f + 180f, 0, 10));
    }

    @Test
    void relativeYawIsPositiveToTheRight() {
        assertEquals(90.0, SoundDirection.relativeYawDegrees(0f, -10, 0), 1e-9);
        assertEquals(-90.0, SoundDirection.relativeYawDegrees(0f, 10, 0), 1e-9);
        assertEquals(180.0, SoundDirection.relativeYawDegrees(0f, 0, -10), 1e-9);
    }

    @Test
    void sectorBoundaries() {
        assertEquals("front", SoundDirection.label(22.4));
        assertEquals("front-right", SoundDirection.label(22.5));
        assertEquals("front", SoundDirection.label(-22.5));
        assertEquals("front-left", SoundDirection.label(-22.6));
        assertEquals("behind", SoundDirection.label(180));
        assertEquals("behind", SoundDirection.label(-180));
        assertEquals("behind-left", SoundDirection.label(-150));
    }
}
