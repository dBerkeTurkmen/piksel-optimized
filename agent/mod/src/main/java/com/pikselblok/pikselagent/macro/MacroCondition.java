package com.pikselblok.pikselagent.macro;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import org.jspecify.annotations.Nullable;

/** What a waitUntil step compares the polled field against. A missing or null field never matches. */
record MacroCondition(Operator operator, JsonElement expected) {
    enum Operator {
        EQUALS("equals"),
        NOT_EQUALS("notEquals"),
        CONTAINS("contains"),
        LESS_THAN("lessThan"),
        GREATER_THAN("greaterThan");

        final String jsonKey;

        Operator(String jsonKey) {
            this.jsonKey = jsonKey;
        }
    }

    MacroCondition {
        if ((operator == Operator.LESS_THAN || operator == Operator.GREATER_THAN) && !isNumber(expected)) {
            throw new IllegalArgumentException(operator.jsonKey + " needs a number");
        }
    }

    boolean matches(@Nullable JsonElement actual) {
        if (actual == null || actual.isJsonNull()) {
            return false;
        }
        return switch (operator) {
            case EQUALS -> sameValue(actual, expected);
            case NOT_EQUALS -> !sameValue(actual, expected);
            case CONTAINS -> contains(actual, expected);
            case LESS_THAN -> isNumber(actual) && actual.getAsDouble() < expected.getAsDouble();
            case GREATER_THAN -> isNumber(actual) && actual.getAsDouble() > expected.getAsDouble();
        };
    }

    /** Numbers compare by value (1 equals 1.0); everything else by JSON equality. */
    private static boolean sameValue(JsonElement actual, JsonElement expected) {
        if (isNumber(actual) && isNumber(expected)) {
            return actual.getAsDouble() == expected.getAsDouble();
        }
        return actual.equals(expected);
    }

    private static boolean contains(JsonElement actual, JsonElement expected) {
        if (actual instanceof JsonArray array) {
            for (JsonElement element : array) {
                if (sameValue(element, expected)) {
                    return true;
                }
            }
            return false;
        }
        String needle = expected.isJsonPrimitive() ? expected.getAsString() : expected.toString();
        String haystack = actual.isJsonPrimitive() ? actual.getAsString() : actual.toString();
        return haystack.contains(needle);
    }

    private static boolean isNumber(JsonElement element) {
        return element instanceof JsonPrimitive primitive && primitive.isNumber();
    }
}
