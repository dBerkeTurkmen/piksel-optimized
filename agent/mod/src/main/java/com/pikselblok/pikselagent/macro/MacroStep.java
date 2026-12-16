package com.pikselblok.pikselagent.macro;

import com.google.gson.JsonObject;
import java.util.List;

/** One parsed macro step; {@link MacroParser} builds them from the /macro/run body. */
sealed interface MacroStep {
    record RouteCall(String path, JsonObject body) implements MacroStep {}

    record Wait(long millis) implements MacroStep {}

    record WaitUntil(String path, JsonObject body, String fieldPath, MacroCondition condition, long timeoutMillis,
            long intervalMillis) implements MacroStep {}

    record Repeat(int count, List<MacroStep> steps) implements MacroStep {
        public Repeat {
            steps = List.copyOf(steps);
        }
    }
}
