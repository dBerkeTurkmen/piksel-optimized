package com.pikselblok.pikselagent;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** Every route of the control API, registered once at startup by each feature's {@code *Routes.register}. */
public final class RouteTable {
    private final Map<String, ApiRoute> routesByPath = new LinkedHashMap<>();

    public void register(ApiRoute route) {
        if (!route.path().startsWith("/")) {
            throw new IllegalArgumentException("route path must start with /: " + route.path());
        }
        if (routesByPath.putIfAbsent(route.path(), route) != null) {
            throw new IllegalStateException("duplicate route " + route.path());
        }
    }

    public void register(String path, String description, JsonObject inputSchema, boolean readOnly, RouteHandler handler) {
        register(new ApiRoute(path, description, inputSchema, readOnly, handler));
    }

    public @Nullable ApiRoute find(String path) {
        return routesByPath.get(path);
    }

    public Collection<ApiRoute> all() {
        return routesByPath.values();
    }

    /** Calls a route in-process, as macros do. Runs on the caller's thread, which must not be the client thread. */
    public JsonElement invoke(String path, JsonObject body) {
        ApiRoute route = find(path);
        if (route == null) {
            throw new IllegalArgumentException("unknown path " + path);
        }
        return route.handler().handle(new ApiRequest(path, Map.of(), body));
    }

    JsonArray describe() {
        JsonArray tools = new JsonArray();
        for (ApiRoute route : routesByPath.values()) {
            JsonObject tool = new JsonObject();
            tool.addProperty("path", route.path());
            tool.addProperty("description", route.description());
            tool.add("inputSchema", route.inputSchema());
            tool.addProperty("readOnly", route.readOnly());
            tools.add(tool);
        }
        return tools;
    }
}
