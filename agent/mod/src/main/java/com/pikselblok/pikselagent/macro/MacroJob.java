package com.pikselblok.pikselagent.macro;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.jspecify.annotations.Nullable;

/** State of one macro run. The macro thread writes it while HTTP workers read it, so every access is synchronized. */
final class MacroJob {
    enum State {
        RUNNING,
        /** Every step ran; with stopOnError false some may have failed (see failedSteps). */
        COMPLETED,
        FAILED,
        CANCELLED;

        String jsonName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    record StepResult(String step, String kind, @Nullable String path, boolean ok, @Nullable String output,
            @Nullable String error, long durationMillis) {
        JsonObject toJson() {
            JsonObject json = new JsonObject();
            json.addProperty("step", step);
            json.addProperty("kind", kind);
            if (path != null) {
                json.addProperty("route", path);
            }
            json.addProperty("ok", ok);
            if (output != null) {
                json.addProperty("output", output);
            }
            if (error != null) {
                json.addProperty("error", error);
            }
            json.addProperty("durationMs", durationMillis);
            return json;
        }
    }

    static final int MAX_KEPT_RESULTS = 200;

    final String id;
    final String name;
    final boolean stopOnError;
    private final long startedAtEpochMillis = System.currentTimeMillis();
    private final long startedAtNanos = System.nanoTime();
    /** Counted down on cancel so waits wake at once instead of sleeping out their time. */
    private final CountDownLatch cancelSignal = new CountDownLatch(1);
    private final Deque<StepResult> keptResults = new ArrayDeque<>();
    private final List<String> startedGotoIds = new ArrayList<>();
    private State state = State.RUNNING;
    private @Nullable String error;
    private @Nullable String currentStep;
    private int executedSteps;
    private int failedSteps;
    private int droppedResults;
    private long finishedAtNanos;

    MacroJob(String id, String name, boolean stopOnError) {
        this.id = id;
        this.name = name;
        this.stopOnError = stopOnError;
    }

    void requestCancel() {
        cancelSignal.countDown();
    }

    boolean isCancelRequested() {
        return cancelSignal.getCount() == 0;
    }

    /** Sleeps up to {@code millis}; returns true if cancellation was requested meanwhile. */
    boolean sleepUnlessCancelled(long millis) throws InterruptedException {
        return cancelSignal.await(millis, TimeUnit.MILLISECONDS);
    }

    synchronized boolean isRunning() {
        return state == State.RUNNING;
    }

    synchronized State state() {
        return state;
    }

    /** Counts a step about to run; returns the new total. */
    synchronized int beginStep(String step) {
        currentStep = step;
        return ++executedSteps;
    }

    synchronized void addResult(StepResult result) {
        if (!result.ok()) {
            failedSteps++;
        }
        keptResults.addLast(result);
        while (keptResults.size() > MAX_KEPT_RESULTS) {
            keptResults.removeFirst();
            droppedResults++;
        }
    }

    synchronized void rememberGotoId(String gotoId) {
        startedGotoIds.add(gotoId);
    }

    synchronized List<String> startedGotoIds() {
        return List.copyOf(startedGotoIds);
    }

    synchronized void finish(State finalState, @Nullable String finalError) {
        if (state != State.RUNNING) {
            return;
        }
        state = finalState;
        error = finalError;
        currentStep = null;
        finishedAtNanos = System.nanoTime();
    }

    synchronized JsonObject toSummaryJson() {
        JsonObject json = new JsonObject();
        json.addProperty("id", id);
        json.addProperty("name", name);
        json.addProperty("state", state.jsonName());
        if (currentStep != null) {
            json.addProperty("currentStep", currentStep);
        }
        json.addProperty("executedSteps", executedSteps);
        json.addProperty("failedSteps", failedSteps);
        if (error != null) {
            json.addProperty("error", error);
        }
        json.addProperty("startedAt", startedAtEpochMillis);
        long end = state == State.RUNNING ? System.nanoTime() : finishedAtNanos;
        json.addProperty("elapsedMs", (end - startedAtNanos) / 1_000_000L);
        return json;
    }

    synchronized JsonObject toStatusJson(int lastResults) {
        JsonObject json = toSummaryJson();
        json.addProperty("stopOnError", stopOnError);
        if (isCancelRequested() && state == State.RUNNING) {
            json.addProperty("cancelRequested", true);
        }
        json.addProperty("droppedResults", droppedResults + Math.max(0, keptResults.size() - lastResults));
        JsonArray results = new JsonArray();
        int skip = Math.max(0, keptResults.size() - lastResults);
        for (StepResult result : keptResults) {
            if (skip-- > 0) {
                continue;
            }
            results.add(result.toJson());
        }
        json.add("results", results);
        return json;
    }
}
