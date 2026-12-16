package com.pikselblok.pikselagent.autopilot;

/**
 * Decides when a Baritone command has finished from periodic "is Baritone busy" samples. A command that is rejected
 * or has nothing to do never becomes busy, so it ends after a short start grace instead of waiting for the timeout.
 */
final class BaritoneRunTracker {
    enum State {
        WAITING_TO_START,
        RUNNING,
        FINISHED,
        NEVER_STARTED,
        TIMED_OUT
    }

    private final long startedAtMillis;
    private final long startGraceMillis;
    private final long timeoutMillis;
    private State state = State.WAITING_TO_START;

    BaritoneRunTracker(long startedAtMillis, long startGraceMillis, long timeoutMillis) {
        this.startedAtMillis = startedAtMillis;
        this.startGraceMillis = startGraceMillis;
        this.timeoutMillis = timeoutMillis;
    }

    State observe(boolean busy, long nowMillis) {
        if (isDone()) {
            return state;
        }
        long elapsedMillis = nowMillis - startedAtMillis;
        if (busy) {
            state = State.RUNNING;
        } else if (state == State.RUNNING) {
            state = State.FINISHED;
            return state;
        } else if (elapsedMillis >= startGraceMillis) {
            state = State.NEVER_STARTED;
            return state;
        }
        if (elapsedMillis >= timeoutMillis) {
            state = State.TIMED_OUT;
        }
        return state;
    }

    boolean isDone() {
        return state == State.FINISHED || state == State.NEVER_STARTED || state == State.TIMED_OUT;
    }
}
