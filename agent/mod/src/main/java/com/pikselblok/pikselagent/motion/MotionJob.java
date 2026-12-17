package com.pikselblok.pikselagent.motion;

import com.google.gson.JsonObject;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/** Common lifecycle of a long-running movement job (look, fly, elytra, ride, combat). Client thread only. */
public abstract class MotionJob {
    public enum State {
        RUNNING,
        ARRIVED,
        DONE,
        FAILED,
        CANCELLED;

        public String jsonName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private final String id;
    private final long timeoutMillis;
    private final long startedAtNanos = System.nanoTime();
    private State state = State.RUNNING;
    private @Nullable String reason;
    private long finishedAtNanos;
    private boolean paused;
    private int ticks;

    protected MotionJob(String id, long timeoutMillis) {
        this.id = id;
        this.timeoutMillis = timeoutMillis;
    }

    public final String id() {
        return id;
    }

    public final boolean isRunning() {
        return state == State.RUNNING;
    }

    public final State state() {
        return state;
    }

    public final void finish(State finalState, String finalReason) {
        if (state != State.RUNNING) {
            return;
        }
        state = finalState;
        reason = finalReason;
        finishedAtNanos = System.nanoTime();
    }

    public final long timeoutMillis() {
        return timeoutMillis;
    }

    public final long elapsedMillis() {
        long end = state == State.RUNNING ? System.nanoTime() : finishedAtNanos;
        return (end - startedAtNanos) / 1_000_000L;
    }

    final void setPaused(boolean nowPaused) {
        paused = nowPaused;
    }

    final void countTick() {
        ticks++;
    }

    /** Ticks this job has actually run (paused ticks excluded). */
    public final int ticks() {
        return ticks;
    }

    public final JsonObject statusJson() {
        JsonObject status = new JsonObject();
        status.addProperty("id", id);
        status.addProperty("state", state.jsonName());
        if (reason != null) {
            status.addProperty("reason", reason);
        }
        status.addProperty("paused", paused);
        addDetails(status);
        status.addProperty("elapsedMs", elapsedMillis());
        return status;
    }

    /** Feature-specific status fields. */
    protected abstract void addDetails(JsonObject status);

    public static double roundToHundredths(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
