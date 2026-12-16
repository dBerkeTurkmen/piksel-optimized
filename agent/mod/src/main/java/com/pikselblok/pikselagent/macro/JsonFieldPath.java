package com.pikselblok.pikselagent.macro;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.jspecify.annotations.Nullable;

/** Dotted path lookup into a route's JSON answer: "state", "position.x", "players.0.name". Empty path = root. */
final class JsonFieldPath {
    private JsonFieldPath() {}

    static @Nullable JsonElement resolve(JsonElement root, String path) {
        if (path.isEmpty()) {
            return root;
        }
        JsonElement current = root;
        for (String segment : path.split("\\.", -1)) {
            if (current instanceof JsonObject object) {
                current = object.get(segment);
            } else if (current instanceof JsonArray array && isIndex(segment)) {
                int index = Integer.parseInt(segment);
                current = index < array.size() ? array.get(index) : null;
            } else {
                return null;
            }
            if (current == null) {
                return null;
            }
        }
        return current;
    }

    private static boolean isIndex(String segment) {
        return !segment.isEmpty() && segment.length() <= 9 && segment.chars().allMatch(Character::isDigit);
    }
}
