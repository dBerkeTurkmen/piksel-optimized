package com.pikselblok.pikselagent.events;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.ApiRequest;
import com.pikselblok.pikselagent.JsonSchema;
import com.pikselblok.pikselagent.RouteTable;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Ordered event stream: what happened since the caller last looked. */
public final class EventRoutes {
    private static final int LOG_CAPACITY = 5000;
    private static final int DEFAULT_LIMIT = 100;
    private static final int MAX_LIMIT = 1000;
    private static final long MAX_WAIT_MILLIS = 30_000;

    private EventRoutes() {}

    /** Returns the log so other packages can add their own event types (see {@link EventTypes}). */
    public static EventLog register(RouteTable table) {
        EventLog log = new EventLog(LOG_CAPACITY);
        PacketEventState packetState = new PacketEventState();
        new ClientEventSource(log, packetState).register();
        new PacketEventSource(log, packetState).register();

        table.register("/events",
                "Events in order after a sequence number (chat, system messages, join/disconnect, dimension change,"
                        + " tab-list joins/leaves, titles, death, health changes, teleports, game mode, level up,"
                        + " container screens, nearby players, sounds). Kept: last " + LOG_CAPACITY + " events since the game"
                        + " started. Call once with afterSequence=-1 to get the current position, then pass the returned"
                        + " nextSequence each time. With waitMs it long-polls and returns as soon as a matching event"
                        + " exists: to react fast, long-poll in a loop (waitMs=25000) instead of sleeping between calls."
                        + " Response: {events:[{sequence, epochMillis, type, payload}], nextSequence,"
                        + " latestSequence, oldestSequence, missed}; missed=true means events after afterSequence were"
                        + " already dropped from the buffer.",
                JsonSchema.object()
                        .integer("afterSequence", "Return events with a higher sequence. 0 (default) = everything kept; -1 = none, just report the latest position", false)
                        .array("types", "string", "Only these event types, see /events/types (default all)", false)
                        .integer("limit", "Max events returned, oldest first (default " + DEFAULT_LIMIT + ", max " + MAX_LIMIT + ")", false)
                        .integer("waitMs", "Long-poll: wait up to this many milliseconds (0-" + MAX_WAIT_MILLIS + ", default 0) for a matching event", false)
                        .build(),
                true,
                request -> readEvents(log, request));
        table.register("/events/types",
                "All event types with their payload fields and how many of each are currently stored.",
                JsonSchema.empty(), true,
                request -> describeTypes(log));
        table.register("/events/clear",
                "Drop all stored events and type counts. Sequence numbers keep increasing, so a reader's nextSequence stays valid.",
                JsonSchema.empty(), false,
                request -> {
                    log.clear();
                    JsonObject result = new JsonObject();
                    result.addProperty("latestSequence", log.latestSequence());
                    return result;
                });
        return log;
    }

    private static JsonObject readEvents(EventLog log, ApiRequest request) {
        long requestedAfter = request.optionalLong("afterSequence", 0);
        long afterSequence = requestedAfter < 0 ? log.latestSequence() : requestedAfter;
        int limit = request.optionalInt("limit", DEFAULT_LIMIT);
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new IllegalArgumentException("limit must be 1-" + MAX_LIMIT);
        }
        long waitMillis = request.optionalLong("waitMs", 0);
        if (waitMillis < 0 || waitMillis > MAX_WAIT_MILLIS) {
            throw new IllegalArgumentException("waitMs must be 0-" + MAX_WAIT_MILLIS);
        }
        Set<String> types = parseTypes(request);
        EventReadResult result;
        try {
            result = waitMillis == 0 || requestedAfter < 0
                    ? log.read(afterSequence, types, limit)
                    : log.await(afterSequence, types, limit, waitMillis);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted while waiting for events", exception);
        }
        JsonArray eventsJson = new JsonArray();
        for (LoggedEvent event : result.events()) {
            JsonObject eventJson = new JsonObject();
            eventJson.addProperty("sequence", event.sequence());
            eventJson.addProperty("epochMillis", event.epochMillis());
            eventJson.addProperty("type", event.type());
            eventJson.add("payload", event.payload());
            eventsJson.add(eventJson);
        }
        JsonObject response = new JsonObject();
        response.add("events", eventsJson);
        response.addProperty("nextSequence", result.nextSequence());
        response.addProperty("latestSequence", result.latestSequence());
        response.addProperty("oldestSequence", result.oldestSequence());
        response.addProperty("missed", result.oldestSequence() > afterSequence + 1);
        return response;
    }

    private static Set<String> parseTypes(ApiRequest request) {
        Set<String> types = new LinkedHashSet<>();
        if (!request.has("types")) {
            return types;
        }
        String raw = request.body().has("types") ? null : request.requiredString("types");
        if (raw != null) {
            for (String type : raw.split(",")) {
                types.add(type.trim());
            }
        } else {
            request.body().getAsJsonArray("types").forEach(element -> types.add(element.getAsString()));
        }
        types.removeIf(String::isEmpty);
        for (String type : types) {
            if (!EventTypes.DESCRIPTIONS.containsKey(type)) {
                throw new IllegalArgumentException("unknown event type " + type + ", see /events/types");
            }
        }
        return types;
    }

    private static JsonObject describeTypes(EventLog log) {
        Map<String, Long> counts = log.countsByType();
        JsonArray typesJson = new JsonArray();
        for (Map.Entry<String, String> entry : EventTypes.DESCRIPTIONS.entrySet()) {
            JsonObject typeJson = new JsonObject();
            typeJson.addProperty("type", entry.getKey());
            typeJson.addProperty("description", entry.getValue());
            typeJson.addProperty("count", counts.getOrDefault(entry.getKey(), 0L));
            typesJson.add(typeJson);
        }
        JsonObject response = new JsonObject();
        response.add("types", typesJson);
        response.addProperty("latestSequence", log.latestSequence());
        return response;
    }
}
