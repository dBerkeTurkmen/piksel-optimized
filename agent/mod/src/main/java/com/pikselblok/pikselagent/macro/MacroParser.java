package com.pikselblok.pikselagent.macro;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/**
 * Validates the whole step list before anything runs, so a typo fails the /macro/run call instead of half-way through
 * a routine. Error messages name the step, e.g. "steps[2].steps[0]".
 */
final class MacroParser {
    static final int MAX_WRITTEN_STEPS = 200;
    static final int MAX_NESTING_DEPTH = 8;
    static final long MAX_WAIT_MILLIS = 600_000;
    static final long DEFAULT_WAIT_UNTIL_TIMEOUT_MILLIS = 30_000;
    static final long DEFAULT_POLL_INTERVAL_MILLIS = 250;
    static final long MIN_POLL_INTERVAL_MILLIS = 50;
    static final int MAX_REPEAT_COUNT = 1000;
    static final String FORBIDDEN_ROUTE = "/macro/run";
    private static final Set<String> STEP_KINDS = Set.of("route", "wait", "waitUntil", "repeat");

    private final Predicate<String> routeExists;
    private int writtenSteps;

    private MacroParser(Predicate<String> routeExists) {
        this.routeExists = routeExists;
    }

    static List<MacroStep> parse(JsonElement stepsJson, Predicate<String> routeExists) {
        return new MacroParser(routeExists).parseSteps(stepsJson, "steps", 1);
    }

    private List<MacroStep> parseSteps(JsonElement stepsJson, String location, int depth) {
        if (!(stepsJson instanceof JsonArray array) || array.isEmpty()) {
            throw new IllegalArgumentException(location + " must be a non-empty array of step objects");
        }
        if (depth > MAX_NESTING_DEPTH) {
            throw new IllegalArgumentException(location + ": repeat nesting deeper than " + MAX_NESTING_DEPTH);
        }
        List<MacroStep> steps = new ArrayList<>();
        for (int index = 0; index < array.size(); index++) {
            String stepLocation = location + "[" + index + "]";
            if (++writtenSteps > MAX_WRITTEN_STEPS) {
                throw new IllegalArgumentException("more than " + MAX_WRITTEN_STEPS + " step objects; use repeat");
            }
            if (!(array.get(index) instanceof JsonObject stepObject)) {
                throw new IllegalArgumentException(stepLocation + " must be an object");
            }
            steps.add(parseStep(stepObject, stepLocation, depth));
        }
        return steps;
    }

    private MacroStep parseStep(JsonObject step, String location, int depth) {
        List<String> kinds = step.keySet().stream().filter(STEP_KINDS::contains).toList();
        if (kinds.size() != 1) {
            throw new IllegalArgumentException(location + " needs exactly one of route, wait, waitUntil, repeat; got "
                    + step.keySet());
        }
        return switch (kinds.getFirst()) {
            case "route" -> new MacroStep.RouteCall(routePath(step.get("route"), location + ".route"),
                    optionalBody(step.get("body"), location + ".body"));
            case "wait" -> new MacroStep.Wait(boundedLong(step.get("wait"), location + ".wait", 0, MAX_WAIT_MILLIS));
            case "waitUntil" -> parseWaitUntil(step.get("waitUntil"), location + ".waitUntil");
            default -> new MacroStep.Repeat(
                    (int) boundedLong(step.get("repeat"), location + ".repeat", 1, MAX_REPEAT_COUNT),
                    parseSteps(required(step, "steps", location), location + ".steps", depth + 1));
        };
    }

    private MacroStep parseWaitUntil(JsonElement json, String location) {
        if (!(json instanceof JsonObject waitUntil)) {
            throw new IllegalArgumentException(location + " must be an object");
        }
        String path = routePath(required(waitUntil, "route", location), location + ".route");
        JsonElement field = required(waitUntil, "field", location);
        if (!(field instanceof JsonPrimitive primitive) || !primitive.isString()) {
            throw new IllegalArgumentException(location + ".field must be a string such as \"state\" or \"position.x\"");
        }
        MacroCondition condition = null;
        for (MacroCondition.Operator operator : MacroCondition.Operator.values()) {
            JsonElement expected = waitUntil.get(operator.jsonKey);
            if (expected == null) {
                continue;
            }
            if (condition != null) {
                throw new IllegalArgumentException(location + " has more than one condition");
            }
            condition = new MacroCondition(operator, expected);
        }
        if (condition == null) {
            throw new IllegalArgumentException(
                    location + " needs one of equals, notEquals, contains, lessThan, greaterThan");
        }
        JsonElement timeout = waitUntil.get("timeoutMs");
        JsonElement interval = waitUntil.get("intervalMs");
        return new MacroStep.WaitUntil(path, optionalBody(waitUntil.get("body"), location + ".body"),
                primitive.getAsString(), condition,
                timeout == null ? DEFAULT_WAIT_UNTIL_TIMEOUT_MILLIS
                        : boundedLong(timeout, location + ".timeoutMs", 0, MAX_WAIT_MILLIS),
                interval == null ? DEFAULT_POLL_INTERVAL_MILLIS
                        : boundedLong(interval, location + ".intervalMs", MIN_POLL_INTERVAL_MILLIS, MAX_WAIT_MILLIS));
    }

    private String routePath(JsonElement json, String location) {
        if (!(json instanceof JsonPrimitive primitive) || !primitive.isString()) {
            throw new IllegalArgumentException(location + " must be a route path string such as \"/look\"");
        }
        String path = primitive.getAsString();
        if (path.equals(FORBIDDEN_ROUTE)) {
            throw new IllegalArgumentException(location + ": a macro cannot start another macro");
        }
        if (!routeExists.test(path)) {
            throw new IllegalArgumentException(location + ": unknown route " + path + "; GET /tools lists them");
        }
        return path;
    }

    private static JsonObject optionalBody(@Nullable JsonElement json, String location) {
        if (json == null || json.isJsonNull()) {
            return new JsonObject();
        }
        if (!(json instanceof JsonObject body)) {
            throw new IllegalArgumentException(location + " must be an object");
        }
        return body;
    }

    private static JsonElement required(JsonObject object, String name, String location) {
        JsonElement value = object.get(name);
        if (value == null || value.isJsonNull()) {
            throw new IllegalArgumentException(location + "." + name + " is missing");
        }
        return value;
    }

    private static long boundedLong(JsonElement json, String location, long minimum, long maximum) {
        if (!(json instanceof JsonPrimitive primitive) || !primitive.isNumber()) {
            throw new IllegalArgumentException(location + " must be a number");
        }
        double value = primitive.getAsDouble();
        if (value != Math.rint(value) || value < minimum || value > maximum) {
            throw new IllegalArgumentException(location + " must be a whole number " + minimum + "-" + maximum);
        }
        return (long) value;
    }
}
