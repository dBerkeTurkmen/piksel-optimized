package com.pikselblok.pikselagent.macro;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.ApiRequest;
import com.pikselblok.pikselagent.JsonSchema;
import com.pikselblok.pikselagent.RouteTable;
import java.util.List;
import org.jspecify.annotations.Nullable;

public final class MacroRoutes {
    private static final int DEFAULT_LAST_RESULTS = 50;

    private static final String RUN_DESCRIPTION = """
            Run a multi-step routine inside the client on its own thread, so an agent does not round-trip per step. \
            Returns at once with {id, state: "running", ...}; poll /macro/status. Each step is an object with exactly \
            one of these keys:
            - {"route": "/look", "body": {"yaw": 180, "pitch": 0}}: call any API route in-process (body optional); \
            its JSON answer is the step output (truncated to 1000 chars in status).
            - {"wait": 500}: sleep this many ms (0-600000).
            - {"waitUntil": {"route": "/goto/status", "body": {}, "field": "state", "equals": "arrived", \
            "timeoutMs": 60000, "intervalMs": 250}}: call the route every intervalMs until the field matches. field \
            is a dotted path into the answer ("state", "position.x", "players.0.name"). Give exactly one of equals, \
            notEquals, contains (substring, or an array element), lessThan, greaterThan (numbers). A missing field \
            never matches; route errors while polling just count as no match. Defaults: timeoutMs 30000 (max \
            600000), intervalMs 250 (min 50). A timeout is a step error.
            - {"repeat": 3, "steps": [...]}: run the nested steps n times (1-1000).
            Options: name (label for /macro/list), stopOnError (default true: the first failing step fails the \
            macro; false: record the error and go on).
            Limits: 4 macros at once, 500 executed steps per macro (a repeat counts its inner steps every \
            iteration), 200 step objects as written, nesting depth 8. A macro cannot call /macro/run. Every route \
            path is checked before anything runs. Cancelling a macro, or a macro failing, also cancels any /goto it \
            started that is still running; a route call in progress finishes before cancellation takes effect.
            Example (walk to a spot, face north, pick hotbar slot 0, read the state): {"name": "to the farm", "steps": [\
            {"route": "/goto", "body": {"x": 120, "y": 64, "z": -40, "tolerance": 2}}, \
            {"waitUntil": {"route": "/goto/status", "field": "state", "notEquals": "running", "timeoutMs": 120000}}, \
            {"waitUntil": {"route": "/goto/status", "field": "state", "equals": "arrived", "timeoutMs": 0}}, \
            {"route": "/look", "body": {"yaw": 180, "pitch": 30}}, {"route": "/hotbar", "body": {"slot": 0}}, \
            {"wait": 500}, {"route": "/state"}]}. The second waitUntil (timeoutMs 0 = check once) fails the macro \
            if the goto ended in any state other than arrived.""";

    private MacroRoutes() {}

    public static void register(RouteTable table) {
        MacroManager manager = new MacroManager(table::invoke);

        table.register("/macro/run", RUN_DESCRIPTION,
                JsonSchema.object()
                        .array("steps", "object", "Step objects as described above, run in order", true)
                        .string("name", "Label shown in /macro/status and /macro/list (optional)", false)
                        .bool("stopOnError", "Stop at the first failing step (default true)", false)
                        .build(),
                false,
                request -> {
                    List<MacroStep> steps = MacroParser.parse(request.requiredJson("steps"),
                            path -> table.find(path) != null);
                    MacroJob job = manager.start(request.optionalString("name", "unnamed"),
                            request.optionalBoolean("stopOnError", true), steps);
                    return job.toStatusJson(0);
                });
        table.register("/macro/status",
                "State of a macro (default: the newest). Fields: id, name, state (running, completed = every step"
                        + " ran, see failedSteps; failed; cancelled), currentStep, executedSteps, failedSteps, error,"
                        + " startedAt (epoch ms), elapsedMs, stopOnError, droppedResults, results (newest last: step"
                        + " label, kind, route, ok, output or error, durationMs). Step labels are 0-based positions"
                        + " joined by dots with @n for the repeat iteration: \"2@1.0\" = inner step 0 of the repeat"
                        + " at step 2, iteration 1. The 200 newest results are kept per macro.",
                JsonSchema.object()
                        .string("id", "Macro id from /macro/run, e.g. \"macro-3\" (optional)", false)
                        .integer("lastResults", "How many of the newest step results to return (default 50, max 200)",
                                false)
                        .build(),
                true,
                request -> {
                    int lastResults = request.optionalInt("lastResults", DEFAULT_LAST_RESULTS);
                    if (lastResults < 0 || lastResults > MacroJob.MAX_KEPT_RESULTS) {
                        throw new IllegalArgumentException("lastResults must be 0-" + MacroJob.MAX_KEPT_RESULTS);
                    }
                    return requireJob(manager.find(optionalId(request)), optionalId(request)).toStatusJson(lastResults);
                });
        table.register("/macro/cancel",
                "Cancel a running macro (default: the newest running one). Waits wake at once; a route call in"
                        + " progress finishes first. Any /goto the macro started and that is still running is"
                        + " cancelled too. Returns the macro status (state may still read running for a moment).",
                JsonSchema.object().string("id", "Macro id to cancel (optional)", false).build(),
                false,
                request -> {
                    MacroJob job = requireJob(manager.findForCancel(optionalId(request)), optionalId(request));
                    job.requestCancel();
                    return job.toStatusJson(0);
                });
        table.register("/macro/list",
                "Recent macros, newest first (up to 32 kept): id, name, state, currentStep, executedSteps,"
                        + " failedSteps, error, startedAt, elapsedMs.",
                JsonSchema.empty(), true,
                request -> {
                    JsonArray jobs = new JsonArray();
                    for (MacroJob job : manager.newestFirst()) {
                        jobs.add(job.toSummaryJson());
                    }
                    JsonObject answer = new JsonObject();
                    answer.add("macros", jobs);
                    return answer;
                });
    }

    private static @Nullable String optionalId(ApiRequest request) {
        return request.has("id") ? request.requiredString("id") : null;
    }

    private static MacroJob requireJob(@Nullable MacroJob job, @Nullable String jobId) {
        if (job == null) {
            throw new IllegalArgumentException(jobId == null ? "no macro to act on" : "unknown or expired macro " + jobId);
        }
        return job;
    }
}
