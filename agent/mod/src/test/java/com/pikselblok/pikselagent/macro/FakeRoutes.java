package com.pikselblok.pikselagent.macro;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/** Route stand-ins for macro tests; records every call as "path body". */
final class FakeRoutes implements MacroRouteInvoker {
    private final Map<String, Function<JsonObject, JsonElement>> handlersByPath = new ConcurrentHashMap<>();
    private final List<String> calls = new ArrayList<>();

    FakeRoutes route(String path, Function<JsonObject, JsonElement> handler) {
        handlersByPath.put(path, handler);
        return this;
    }

    FakeRoutes answering(String path, String json) {
        return route(path, body -> TestJson.parse(json));
    }

    boolean exists(String path) {
        return handlersByPath.containsKey(path);
    }

    @Override
    public JsonElement invoke(String path, JsonObject body) {
        synchronized (calls) {
            calls.add(path + " " + body);
        }
        Function<JsonObject, JsonElement> handler = handlersByPath.get(path);
        if (handler == null) {
            throw new IllegalArgumentException("unknown path " + path);
        }
        return handler.apply(body);
    }

    List<String> calls() {
        synchronized (calls) {
            return List.copyOf(calls);
        }
    }
}
