package com.pikselblok.pikselagent.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

class SoundRepeatLimiterTest {
    @Test
    void holdsBackRepeatsWithinWindowAndReportsTheirCount() {
        SoundRepeatLimiter limiter = new SoundRepeatLimiter(2000);
        assertEquals(OptionalInt.of(0), limiter.admit("step@0,0,0", 1000));
        assertTrue(limiter.admit("step@0,0,0", 1400).isEmpty());
        assertTrue(limiter.admit("step@0,0,0", 2999).isEmpty());
        assertEquals(OptionalInt.of(2), limiter.admit("step@0,0,0", 3000));
        assertEquals(OptionalInt.of(0), limiter.admit("step@0,0,0", 5000));
    }

    @Test
    void keysAreIndependent() {
        SoundRepeatLimiter limiter = new SoundRepeatLimiter(2000);
        assertEquals(OptionalInt.of(0), limiter.admit("zombie@0,0,0", 0));
        assertEquals(OptionalInt.of(0), limiter.admit("zombie@1,0,0", 10));
        assertEquals(OptionalInt.of(0), limiter.admit("creeper@0,0,0", 20));
        assertTrue(limiter.admit("zombie@0,0,0", 30).isEmpty());
    }

    @Test
    void pruningKeepsKeysInsideTheWindow() {
        SoundRepeatLimiter limiter = new SoundRepeatLimiter(100);
        for (int index = 0; index < 600; index++) {
            limiter.admit("old" + index, 0);
        }
        assertEquals(OptionalInt.of(0), limiter.admit("recent", 50));
        for (int index = 0; index < 600; index++) {
            limiter.admit("new" + index, 1000);
        }
        assertTrue(limiter.admit("new1", 1050).isEmpty());
    }
}
