package com.pikselblok.pikselagent.packets;

import com.google.gson.JsonElement;
import com.pikselblok.pikselagent.ApiRequest;
import com.pikselblok.pikselagent.JsonSchema;
import com.pikselblok.pikselagent.PacketDirection;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/** The direction/type filter parameters shared by query and session routes: one schema, one parser. */
final class PacketRequestParameters {
    private PacketRequestParameters() {}

    static JsonSchema addFilterSchema(JsonSchema schema) {
        return schema
                .stringEnum("direction", "Only this direction (INBOUND = server to client). Default both.", false,
                        "INBOUND", "OUTBOUND")
                .array("types", "string",
                        "Keep only packets whose type id or class name contains one of these case-insensitive"
                                + " substrings, e.g. [\"system_chat\", \"player_info\"]. Default all.",
                        false)
                .array("excludeTypes", "string",
                        "Drop packets whose type id or class name contains one of these substrings, e.g."
                                + " [\"move_entity\", \"level_chunk\", \"keep_alive\"]",
                        false);
    }

    static PacketFilter parseFilter(ApiRequest request) {
        return new PacketFilter(
                parseDirection(request), stringList(request, "types"), stringList(request, "excludeTypes"));
    }

    private static @Nullable PacketDirection parseDirection(ApiRequest request) {
        String direction = request.optionalString("direction", "").strip();
        if (direction.isEmpty()) {
            return null;
        }
        try {
            return PacketDirection.valueOf(direction.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("direction must be INBOUND or OUTBOUND, got " + direction, exception);
        }
    }

    /** A JSON array of strings, or a comma-separated string (the query-string form). */
    static List<String> stringList(ApiRequest request, String name) {
        if (!request.has(name)) {
            return List.of();
        }
        JsonElement bodyValue = request.body().get(name);
        List<String> values = new ArrayList<>();
        if (bodyValue != null && bodyValue.isJsonArray()) {
            for (JsonElement item : bodyValue.getAsJsonArray()) {
                values.add(item.getAsString());
            }
            return values;
        }
        for (String part : request.optionalString(name, "").split(",")) {
            values.add(part);
        }
        return values;
    }

    static int boundedInt(ApiRequest request, String name, int fallback, int minimum, int maximum) {
        int value = request.optionalInt(name, fallback);
        if (value < minimum || value > maximum) {
            throw new IllegalArgumentException(name + " must be between " + minimum + " and " + maximum);
        }
        return value;
    }
}
