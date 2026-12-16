package com.pikselblok.pikselagent.macro;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Runs a parsed step list for one job on the calling (macro) thread. Step labels are 0-based positions joined by dots,
 * with "@n" for the repeat iteration: "2@1.0" is inner step 0 of the repeat at step 2, first iteration.
 */
final class MacroInterpreter {
    static final int MAX_EXECUTED_STEPS = 500;
    static final int MAX_OUTPUT_CHARS = 1000;
    static final String GOTO_START_ROUTE = "/goto";
    static final String GOTO_CANCEL_ROUTE = "/goto/cancel";

    /** Ends the run early: a failing step with stopOnError, the step limit, or cancellation. */
    private static final class MacroStop extends RuntimeException {
        final boolean cancelled;

        MacroStop(String message, boolean cancelled) {
            super(message, null, false, false);
            this.cancelled = cancelled;
        }
    }

    private final MacroRouteInvoker invoker;
    private final MacroJob job;

    MacroInterpreter(MacroRouteInvoker invoker, MacroJob job) {
        this.invoker = invoker;
        this.job = job;
    }

    void run(List<MacroStep> steps) {
        try {
            runSequence(steps, "");
            job.finish(MacroJob.State.COMPLETED, null);
        } catch (MacroStop stop) {
            job.finish(stop.cancelled ? MacroJob.State.CANCELLED : MacroJob.State.FAILED, stop.getMessage());
        } catch (RuntimeException unexpected) {
            job.finish(MacroJob.State.FAILED, "macro crashed: " + unexpected);
        } finally {
            if (job.state() != MacroJob.State.COMPLETED) {
                cancelStartedGotos();
            }
        }
    }

    private void runSequence(List<MacroStep> steps, String labelPrefix) {
        for (int index = 0; index < steps.size(); index++) {
            String label = labelPrefix + index;
            switch (steps.get(index)) {
                case MacroStep.RouteCall call -> runRouteCall(call, label);
                case MacroStep.Wait wait -> runWait(wait, label);
                case MacroStep.WaitUntil waitUntil -> runWaitUntil(waitUntil, label);
                case MacroStep.Repeat repeat -> {
                    for (int iteration = 1; iteration <= repeat.count(); iteration++) {
                        runSequence(repeat.steps(), label + "@" + iteration + ".");
                    }
                }
            }
        }
    }

    private void runRouteCall(MacroStep.RouteCall call, String label) {
        beginStep(label);
        long startedAt = System.nanoTime();
        try {
            JsonElement answer = invoker.invoke(call.path(), call.body().deepCopy());
            if (call.path().equals(GOTO_START_ROUTE) && answer instanceof JsonObject object
                    && object.get("id") instanceof JsonElement id && id.isJsonPrimitive()) {
                job.rememberGotoId(id.getAsString());
            }
            job.addResult(new MacroJob.StepResult(label, "route", call.path(), true, truncate(answer.toString()), null,
                    millisSince(startedAt)));
        } catch (RuntimeException exception) {
            failStep(new MacroJob.StepResult(label, "route", call.path(), false, null, describe(exception),
                    millisSince(startedAt)));
        }
    }

    private void runWait(MacroStep.Wait wait, String label) {
        beginStep(label);
        long startedAt = System.nanoTime();
        sleepOrStop(wait.millis());
        job.addResult(new MacroJob.StepResult(label, "wait", null, true, null, null, millisSince(startedAt)));
    }

    private void runWaitUntil(MacroStep.WaitUntil waitUntil, String label) {
        beginStep(label);
        long startedAt = System.nanoTime();
        long deadline = startedAt + waitUntil.timeoutMillis() * 1_000_000L;
        int polls = 0;
        String lastSeen = "nothing yet";
        while (true) {
            polls++;
            try {
                JsonElement answer = invoker.invoke(waitUntil.path(), waitUntil.body().deepCopy());
                JsonElement field = JsonFieldPath.resolve(answer, waitUntil.fieldPath());
                if (waitUntil.condition().matches(field)) {
                    job.addResult(new MacroJob.StepResult(label, "waitUntil", waitUntil.path(), true,
                            truncate("matched after " + polls + " polls: " + waitUntil.fieldPath() + " = " + field),
                            null, millisSince(startedAt)));
                    return;
                }
                lastSeen = field == null ? "field missing" : waitUntil.fieldPath() + " = " + field;
            } catch (RuntimeException exception) {
                lastSeen = "route error: " + describe(exception);
            }
            long remainingNanos = deadline - System.nanoTime();
            if (remainingNanos <= 0) {
                failStep(new MacroJob.StepResult(label, "waitUntil", waitUntil.path(), false, null,
                        truncate("timed out after " + waitUntil.timeoutMillis() + " ms and " + polls + " polls; last: "
                                + lastSeen),
                        millisSince(startedAt)));
                return;
            }
            sleepOrStop(Math.min(waitUntil.intervalMillis(), remainingNanos / 1_000_000L + 1));
        }
    }

    private void beginStep(String label) {
        if (job.isCancelRequested()) {
            throw new MacroStop("cancelled before step " + label, true);
        }
        if (job.beginStep(label) > MAX_EXECUTED_STEPS) {
            throw new MacroStop("step limit of " + MAX_EXECUTED_STEPS + " executed steps reached at step " + label,
                    false);
        }
    }

    private void failStep(MacroJob.StepResult result) {
        job.addResult(result);
        if (job.isCancelRequested()) {
            throw new MacroStop("cancelled during step " + result.step(), true);
        }
        if (job.stopOnError) {
            throw new MacroStop("step " + result.step() + " failed: " + result.error(), false);
        }
    }

    private void sleepOrStop(long millis) {
        try {
            if (job.sleepUnlessCancelled(millis)) {
                throw new MacroStop("cancelled while waiting", true);
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new MacroStop("macro thread interrupted", true);
        }
    }

    /** A /goto the macro started would keep walking after the macro stopped, so stop it too. */
    private void cancelStartedGotos() {
        boolean wasInterrupted = Thread.interrupted();
        for (String gotoId : job.startedGotoIds()) {
            JsonObject body = new JsonObject();
            body.addProperty("id", gotoId);
            try {
                invoker.invoke(GOTO_CANCEL_ROUTE, body);
            } catch (RuntimeException ignored) {
                // Best effort: the goto may have finished, or the player left the world.
            }
        }
        if (wasInterrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private static String describe(RuntimeException exception) {
        return exception.getMessage() != null ? exception.getMessage() : exception.toString();
    }

    static @Nullable String truncate(@Nullable String text) {
        if (text == null || text.length() <= MAX_OUTPUT_CHARS) {
            return text;
        }
        return text.substring(0, MAX_OUTPUT_CHARS) + "...(" + text.length() + " chars, truncated)";
    }

    private static long millisSince(long startedAtNanos) {
        return (System.nanoTime() - startedAtNanos) / 1_000_000L;
    }
}
