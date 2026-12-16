package com.pikselblok.pikselagent.autopilot;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.pikselblok.pikselagent.autopilot.BaritoneRunTracker.State;
import org.junit.jupiter.api.Test;

class BaritoneRunTrackerTest {
    private static final long GRACE = 3_000;
    private static final long TIMEOUT = 60_000;

    @Test
    void finishesWhenBusyTurnsIdle() {
        BaritoneRunTracker tracker = new BaritoneRunTracker(0, GRACE, TIMEOUT);
        assertEquals(State.WAITING_TO_START, tracker.observe(false, 250));
        assertEquals(State.RUNNING, tracker.observe(true, 500));
        assertEquals(State.RUNNING, tracker.observe(true, 10_000));
        assertEquals(State.FINISHED, tracker.observe(false, 10_250));
        assertEquals(State.FINISHED, tracker.observe(true, 10_500));
    }

    @Test
    void commandThatNeverRunsEndsAfterTheGrace() {
        BaritoneRunTracker tracker = new BaritoneRunTracker(0, GRACE, TIMEOUT);
        assertEquals(State.WAITING_TO_START, tracker.observe(false, 2_999));
        assertEquals(State.NEVER_STARTED, tracker.observe(false, 3_000));
    }

    @Test
    void longRunTimesOutWhileStillBusy() {
        BaritoneRunTracker tracker = new BaritoneRunTracker(0, GRACE, TIMEOUT);
        tracker.observe(true, 1_000);
        assertEquals(State.RUNNING, tracker.observe(true, 59_999));
        assertEquals(State.TIMED_OUT, tracker.observe(true, 60_000));
    }
}
