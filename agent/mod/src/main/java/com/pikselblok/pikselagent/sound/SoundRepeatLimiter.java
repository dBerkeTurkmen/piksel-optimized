package com.pikselblok.pikselagent.sound;

import java.util.HashMap;
import java.util.Map;
import java.util.OptionalInt;

/**
 * Lets one sound per key through per window (footsteps, rain, mob ambience would otherwise flood the event log) and
 * counts what it held back. Not thread-safe: the sound listener calls it on the client thread only.
 */
final class SoundRepeatLimiter {
    private static final int PRUNE_THRESHOLD = 512;

    private record KeyState(long lastAdmittedMillis, int suppressedSinceAdmitted) {}

    private final long windowMillis;
    private final Map<String, KeyState> statesByKey = new HashMap<>();

    SoundRepeatLimiter(long windowMillis) {
        if (windowMillis < 0) {
            throw new IllegalArgumentException("windowMillis must not be negative");
        }
        this.windowMillis = windowMillis;
    }

    /** Admitted: how many repeats of this key were held back since the last admitted one. Empty: held back. */
    OptionalInt admit(String key, long nowMillis) {
        KeyState state = statesByKey.get(key);
        if (state != null && nowMillis - state.lastAdmittedMillis() < windowMillis) {
            statesByKey.put(key, new KeyState(state.lastAdmittedMillis(), state.suppressedSinceAdmitted() + 1));
            return OptionalInt.empty();
        }
        if (statesByKey.size() >= PRUNE_THRESHOLD) {
            statesByKey.values().removeIf(old -> nowMillis - old.lastAdmittedMillis() >= windowMillis);
        }
        statesByKey.put(key, new KeyState(nowMillis, 0));
        return OptionalInt.of(state == null ? 0 : state.suppressedSinceAdmitted());
    }
}
