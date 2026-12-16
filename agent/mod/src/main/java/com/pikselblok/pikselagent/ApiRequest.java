package com.pikselblok.pikselagent;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Map;

/** Parameters of one call. A field is looked up in the JSON body first, then in the query string. */
public final class ApiRequest {
    private final String path;
    private final Map<String, String> query;
    private final JsonObject body;

    public ApiRequest(String path, Map<String, String> query, JsonObject body) {
        this.path = path;
        this.query = Map.copyOf(query);
        this.body = body;
    }

    public String path() {
        return path;
    }

    public JsonObject body() {
        return body;
    }

    public boolean has(String name) {
        return (body.has(name) && !body.get(name).isJsonNull()) || query.containsKey(name);
    }

    public String requiredString(String name) {
        return raw(name).getAsString();
    }

    public int requiredInt(String name) {
        return raw(name).getAsInt();
    }

    public double requiredDouble(String name) {
        return raw(name).getAsDouble();
    }

    public JsonElement requiredJson(String name) {
        if (!body.has(name) || body.get(name).isJsonNull()) {
            throw new IllegalArgumentException("missing field " + name);
        }
        return body.get(name);
    }

    public String optionalString(String name, String fallback) {
        return has(name) ? raw(name).getAsString() : fallback;
    }

    public int optionalInt(String name, int fallback) {
        return has(name) ? raw(name).getAsInt() : fallback;
    }

    public long optionalLong(String name, long fallback) {
        return has(name) ? raw(name).getAsLong() : fallback;
    }

    public double optionalDouble(String name, double fallback) {
        return has(name) ? raw(name).getAsDouble() : fallback;
    }

    public boolean optionalBoolean(String name, boolean fallback) {
        return has(name) ? raw(name).getAsBoolean() : fallback;
    }

    private JsonElement raw(String name) {
        if (body.has(name) && !body.get(name).isJsonNull()) {
            return body.get(name);
        }
        String value = query.get(name);
        if (value == null) {
            throw new IllegalArgumentException("missing field " + name);
        }
        return new com.google.gson.JsonPrimitive(value);
    }
}
