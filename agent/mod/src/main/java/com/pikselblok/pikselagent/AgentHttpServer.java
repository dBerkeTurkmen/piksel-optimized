package com.pikselblok.pikselagent;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;

/** Loopback-only control API. {@code GET /tools} is open and lists every route; all other paths need the token. */
final class AgentHttpServer {
    private static final Gson GSON = new Gson();

    private final HttpServer httpServer;
    private final RouteTable routeTable;
    private final AccessToken accessToken;

    AgentHttpServer(int port, RouteTable routeTable, AccessToken accessToken) throws IOException {
        this.routeTable = routeTable;
        this.accessToken = accessToken;
        this.httpServer = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 0);
        // Several workers: event long-polls and running jobs must not block other calls.
        httpServer.setExecutor(Executors.newCachedThreadPool(runnable -> {
            Thread thread = new Thread(runnable, "piksel-agent-http");
            thread.setDaemon(true);
            return thread;
        }));
        httpServer.createContext("/", this::route);
    }

    void start() {
        httpServer.start();
    }

    private void route(HttpExchange exchange) throws IOException {
        // The exchange must stay open through the catch blocks so errors can still be answered.
        try (exchange) {
            routeOpenExchange(exchange);
        }
    }

    private void routeOpenExchange(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        if (path.equals("/tools")) {
            respond(exchange, 200, routeTable.describe());
            return;
        }
        if (!accessToken.matchesAuthorizationHeader(exchange.getRequestHeaders().getFirst("Authorization"))) {
            respond(exchange, 401, error("missing or wrong bearer token; read it from "
                    + AccessToken.tokenFile(exchange.getLocalAddress().getPort())));
            return;
        }
        try {
            ApiRoute route = routeTable.find(path);
            if (route == null) {
                throw new IllegalArgumentException("unknown path " + path + "; GET /tools lists the routes");
            }
            ApiRequest request = new ApiRequest(path, parseQuery(exchange.getRequestURI().getRawQuery()), readBody(exchange));
            respond(exchange, 200, route.handler().handle(request));
        } catch (IllegalArgumentException | IllegalStateException | JsonParseException
                | UnsupportedOperationException | ClassCastException exception) {
            respond(exchange, 400, error(exception.getMessage()));
        } catch (RuntimeException exception) {
            AgentClientMod.LOGGER.warn("agent control request {} failed", path, exception);
            respond(exchange, 500, error(exception.toString()));
        }
    }

    private static Map<String, String> parseQuery(String rawQuery) {
        Map<String, String> query = new HashMap<>();
        if (rawQuery == null || rawQuery.isEmpty()) {
            return query;
        }
        for (String pair : rawQuery.split("&")) {
            int equals = pair.indexOf('=');
            String name = equals < 0 ? pair : pair.substring(0, equals);
            String value = equals < 0 ? "" : pair.substring(equals + 1);
            query.put(URLDecoder.decode(name, StandardCharsets.UTF_8), URLDecoder.decode(value, StandardCharsets.UTF_8));
        }
        return query;
    }

    private static JsonObject readBody(HttpExchange exchange) throws IOException {
        try (InputStream input = exchange.getRequestBody()) {
            String text = new String(input.readAllBytes(), StandardCharsets.UTF_8).strip();
            return text.isEmpty() ? new JsonObject() : GSON.fromJson(text, JsonObject.class);
        }
    }

    private static JsonObject error(String message) {
        JsonObject json = new JsonObject();
        json.addProperty("error", message);
        return json;
    }

    private static void respond(HttpExchange exchange, int status, JsonElement json) throws IOException {
        byte[] bytes = GSON.toJson(json).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }
}
