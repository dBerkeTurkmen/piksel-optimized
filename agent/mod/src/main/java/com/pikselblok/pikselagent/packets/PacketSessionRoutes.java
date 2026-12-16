package com.pikselblok.pikselagent.packets;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.JsonSchema;
import com.pikselblok.pikselagent.RouteTable;

/** Routes that record packets to JSON-lines files for later offline analysis. */
final class PacketSessionRoutes {
    private PacketSessionRoutes() {}

    static void register(RouteTable table, PacketSessionRecorder sessionRecorder) {
        table.register("/packets/session/start",
                "Start recording packets to a JSON-lines file <gameDir>/agent-client/sessions/<timestamp>[-name].jsonl,"
                        + " one packet per line: {seq, ms, dir, phase, type, class, fields}. Only one session at a"
                        + " time. Written by a background thread; if the disk falls behind, lines are dropped and"
                        + " counted (linesDropped). Returns the absolute file path.",
                PacketRequestParameters.addFilterSchema(JsonSchema.object())
                        .string("name", "Optional label appended to the file name (letters, digits, _ and - kept)",
                                false)
                        .build(),
                false,
                request -> statusJson(sessionRecorder.start(
                        request.has("name") ? request.requiredString("name") : null,
                        PacketRequestParameters.parseFilter(request))));
        table.register("/packets/session/stop",
                "Stop the recording session, flush the file and return its path and line counts.",
                JsonSchema.empty(), false,
                request -> statusJson(sessionRecorder.stop()));
        table.register("/packets/session/list",
                "The active session (if any) and the newest session files with absolute path, size in bytes and"
                        + " last-modified epoch millis.",
                JsonSchema.object().integer("limit", "Max files listed, newest first, default 20, max 500", false)
                        .build(),
                true,
                request -> {
                    int limit = PacketRequestParameters.boundedInt(request, "limit", 20, 1, 500);
                    JsonObject json = new JsonObject();
                    PacketSessionWriter.Status active = sessionRecorder.activeStatus();
                    if (active != null) {
                        json.add("active", statusJson(active));
                    }
                    JsonArray files = new JsonArray();
                    for (PacketSessionRecorder.SessionFile file : sessionRecorder.listFiles(limit)) {
                        JsonObject fileJson = new JsonObject();
                        fileJson.addProperty("path", file.path().toString());
                        fileJson.addProperty("bytes", file.bytes());
                        fileJson.addProperty("modifiedMs", file.modifiedEpochMillis());
                        files.add(fileJson);
                    }
                    json.add("files", files);
                    return json;
                });
    }

    private static JsonObject statusJson(PacketSessionWriter.Status status) {
        JsonObject json = new JsonObject();
        json.addProperty("path", status.path().toString());
        json.addProperty("startedMs", status.startedEpochMillis());
        if (status.stoppedEpochMillis() != null) {
            json.addProperty("stoppedMs", status.stoppedEpochMillis());
        }
        json.addProperty("linesWritten", status.linesWritten());
        json.addProperty("linesDropped", status.linesDropped());
        json.addProperty("linesQueued", status.linesQueued());
        if (status.writeError() != null) {
            json.addProperty("writeError", status.writeError());
        }
        return json;
    }
}
