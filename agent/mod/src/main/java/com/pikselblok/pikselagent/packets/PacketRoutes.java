package com.pikselblok.pikselagent.packets;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.ApiRequest;
import com.pikselblok.pikselagent.JsonSchema;
import com.pikselblok.pikselagent.PacketTap;
import com.pikselblok.pikselagent.RouteTable;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;

/** Packet log routes; also wires the recorder into {@link PacketTap} and registers the session and send routes. */
public final class PacketRoutes {
    private static final int DEFAULT_QUERY_LIMIT = 50;
    private static final int MAX_QUERY_LIMIT = 1_000;
    private static final int MAX_QUERY_LIMIT_WITH_FIELDS = 200;
    private static final int MAX_GET_SEQUENCES = 50;
    private static final int SESSION_QUEUE_CAPACITY = 20_000;

    private PacketRoutes() {}

    public static void register(RouteTable table) {
        PacketLog packetLog = new PacketLog(PacketLog.DEFAULT_MAX_ENTRIES, PacketLog.DEFAULT_MAX_FIELDS_CHARS);
        PacketSessionRecorder sessionRecorder = new PacketSessionRecorder(
                () -> Minecraft.getInstance().gameDirectory.toPath().resolve("agent-client").resolve("sessions"),
                SESSION_QUEUE_CAPACITY);
        PacketTap.addListener(new PacketRecorder(packetLog, sessionRecorder));

        table.register("/packets/query",
                "List captured packets (both directions, every protocol phase) from the in-memory log of the last "
                        + PacketLog.DEFAULT_MAX_ENTRIES + " packets. Each item: seq (increasing id), ms (epoch millis),"
                        + " dir, phase (play/configuration/login/status/handshake), type (e.g. minecraft:system_chat)."
                        + " Without afterSequence returns the newest matches; with it, the oldest matches after that"
                        + " seq (poll with nextAfterSequence). Fields are omitted unless includeFields=true; prefer"
                        + " /packets/get for a few packets' fields. Chunk/light data is never kept, only coordinates.",
                PacketRequestParameters.addFilterSchema(JsonSchema.object())
                        .integer("afterSequence", "Only packets with seq greater than this (default 0 = newest)", false)
                        .integer("sinceMillis", "Only packets at or after this epoch-millisecond time", false)
                        .integer("lastSeconds", "Only packets from the last N seconds", false)
                        .integer("limit", "Max packets returned, default " + DEFAULT_QUERY_LIMIT + ", max "
                                + MAX_QUERY_LIMIT + " (" + MAX_QUERY_LIMIT_WITH_FIELDS + " with includeFields)", false)
                        .bool("includeFields", "Add class name and decoded fields to each packet (default false)",
                                false)
                        .build(),
                true,
                request -> query(packetLog, request));
        table.register("/packets/get",
                "Decoded fields of specific captured packets by seq (from /packets/query). Fields are a reflective"
                        + " dump: depth-capped, collections show at most 20 items plus size, strings at most 256"
                        + " chars, chat components as plain text, items as id+count, byte arrays as length.",
                JsonSchema.object()
                        .array("sequences", "integer", "Up to " + MAX_GET_SEQUENCES + " seq numbers", true)
                        .build(),
                true,
                request -> getBySequence(packetLog, request));
        table.register("/packets/stats",
                "Packet counts and rates (per second) per type and direction over a recent time window, computed"
                        + " from the in-memory log; coveredSeconds is shorter than the window when the log already"
                        + " evicted older packets. Also returns log totals.",
                PacketRequestParameters.addFilterSchema(JsonSchema.object())
                        .integer("windowSeconds", "Window length in seconds, default 60, max 3600", false)
                        .integer("limit", "Max type rows, highest count first, default 30, max 500", false)
                        .build(),
                true,
                request -> stats(packetLog, request));
        table.register("/packets/types",
                "Every distinct packet type seen since the client started (or since /packets/clear), with lifetime"
                        + " count and last-seen epoch millis; not limited by the log size.",
                JsonSchema.object()
                        .stringEnum("direction", "Only this direction. Default both.", false, "INBOUND", "OUTBOUND")
                        .build(),
                true,
                request -> types(packetLog, request));
        table.register("/packets/clear",
                "Empty the packet log and the lifetime type counts. Sequence numbers keep increasing.",
                JsonSchema.empty(), false,
                request -> {
                    packetLog.clear();
                    JsonObject json = new JsonObject();
                    json.addProperty("ok", "packet log cleared");
                    return json;
                });
        PacketSessionRoutes.register(table, sessionRecorder);
        PacketSendRoutes.register(table, packetLog);
    }

    private static JsonObject query(PacketLog packetLog, ApiRequest request) {
        boolean includeFields = request.optionalBoolean("includeFields", false);
        int limit = PacketRequestParameters.boundedInt(request, "limit", DEFAULT_QUERY_LIMIT, 1,
                includeFields ? MAX_QUERY_LIMIT_WITH_FIELDS : MAX_QUERY_LIMIT);
        long sinceMillis = request.optionalLong("sinceMillis", 0);
        if (request.has("lastSeconds")) {
            sinceMillis = Math.max(sinceMillis, System.currentTimeMillis() - request.optionalLong("lastSeconds", 0) * 1000);
        }
        PacketQuery query = new PacketQuery(
                PacketRequestParameters.parseFilter(request), request.optionalLong("afterSequence", 0), sinceMillis,
                limit);
        PacketQuery.Result result = packetLog.query(query);
        JsonArray packets = new JsonArray();
        for (PacketLogEntry entry : result.entries()) {
            packets.add(PacketJson.summary(entry, includeFields));
        }
        JsonObject json = new JsonObject();
        json.addProperty("matched", result.matchedTotal());
        json.addProperty("returned", result.entries().size());
        json.addProperty("newestSequence", packetLog.totals().newestSequence());
        if (!result.entries().isEmpty()) {
            json.addProperty("nextAfterSequence", result.entries().getLast().sequence());
        }
        json.add("packets", packets);
        return json;
    }

    private static JsonObject getBySequence(PacketLog packetLog, ApiRequest request) {
        JsonArray requested = request.requiredJson("sequences").getAsJsonArray();
        if (requested.size() > MAX_GET_SEQUENCES) {
            throw new IllegalArgumentException("at most " + MAX_GET_SEQUENCES + " sequences per call");
        }
        JsonArray packets = new JsonArray();
        List<Long> missing = new ArrayList<>();
        for (int index = 0; index < requested.size(); index++) {
            long sequence = requested.get(index).getAsLong();
            PacketLogEntry entry = packetLog.findBySequence(sequence);
            if (entry == null) {
                missing.add(sequence);
            } else {
                packets.add(PacketJson.summary(entry, true));
            }
        }
        JsonObject json = new JsonObject();
        json.add("packets", packets);
        if (!missing.isEmpty()) {
            JsonArray missingJson = new JsonArray();
            missing.forEach(missingJson::add);
            json.add("notInLog", missingJson);
        }
        return json;
    }

    private static JsonObject stats(PacketLog packetLog, ApiRequest request) {
        int windowSeconds = PacketRequestParameters.boundedInt(request, "windowSeconds", 60, 1, 3600);
        int limit = PacketRequestParameters.boundedInt(request, "limit", 30, 1, 500);
        PacketFilter filter = PacketRequestParameters.parseFilter(request);
        PacketLog.Totals totals = packetLog.totals();
        List<PacketLogEntry> matching = packetLog.snapshot().stream().filter(filter::matches).toList();
        PacketStatistics.WindowStatistics window = PacketStatistics.compute(
                matching, totals.evictedSinceClear() > 0, System.currentTimeMillis(), windowSeconds * 1000L);
        JsonObject json = new JsonObject();
        json.addProperty("windowSeconds", windowSeconds);
        json.addProperty("coveredSeconds", window.coveredSeconds());
        json.addProperty("windowFullyCovered", window.windowFullyCovered());
        json.addProperty("total", window.totalCount());
        json.addProperty("totalPerSecond", window.totalPerSecond());
        json.addProperty("inbound", window.inboundCount());
        json.addProperty("outbound", window.outboundCount());
        JsonArray rows = new JsonArray();
        for (PacketStatistics.TypeRate rate : window.types().subList(0, Math.min(limit, window.types().size()))) {
            JsonObject row = new JsonObject();
            row.addProperty("dir", rate.direction().name());
            row.addProperty("type", rate.typeId());
            row.addProperty("count", rate.count());
            row.addProperty("perSecond", rate.perSecond());
            rows.add(row);
        }
        json.addProperty("distinctTypes", window.types().size());
        json.add("types", rows);
        JsonObject log = new JsonObject();
        log.addProperty("appendedSinceClear", totals.appendedSinceClear());
        log.addProperty("retained", totals.retainedEntries());
        log.addProperty("evicted", totals.evictedSinceClear());
        log.addProperty("oldestRetainedMs", totals.oldestRetainedEpochMillis());
        log.addProperty("newestSequence", totals.newestSequence());
        json.add("log", log);
        return json;
    }

    private static JsonObject types(PacketLog packetLog, ApiRequest request) {
        String direction = request.optionalString("direction", "");
        JsonArray rows = new JsonArray();
        for (PacketLog.TypeCount typeCount : packetLog.lifetimeTypeCounts()) {
            if (!direction.isEmpty() && !typeCount.direction().name().equalsIgnoreCase(direction)) {
                continue;
            }
            JsonObject row = new JsonObject();
            row.addProperty("dir", typeCount.direction().name());
            row.addProperty("type", typeCount.typeId());
            row.addProperty("count", typeCount.count());
            row.addProperty("lastMs", typeCount.lastSeenEpochMillis());
            rows.add(row);
        }
        JsonObject json = new JsonObject();
        json.addProperty("distinctTypes", rows.size());
        json.add("types", rows);
        return json;
    }
}
