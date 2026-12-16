package com.pikselblok.pikselagent.packets;

import com.google.gson.JsonObject;
import com.google.gson.Gson;
import com.google.gson.JsonElement;

/** JSON shapes of a log entry, shared by query responses and session files. */
final class PacketJson {
    private static final Gson GSON = new Gson();

    private PacketJson() {}

    static JsonObject summary(PacketLogEntry entry, boolean includeFields) {
        JsonObject json = new JsonObject();
        json.addProperty("seq", entry.sequence());
        json.addProperty("ms", entry.epochMillis());
        json.addProperty("dir", entry.direction().name());
        json.addProperty("phase", entry.phase());
        json.addProperty("type", entry.typeId());
        if (includeFields) {
            json.addProperty("class", entry.className());
            json.add("fields", GSON.fromJson(entry.fieldsJson(), JsonElement.class));
        }
        return json;
    }

    // Appends the stored field JSON as text: re-parsing it on the hot path just to write it back would be waste.
    static String sessionLine(PacketLogEntry entry) {
        JsonObject head = summary(entry, false);
        head.addProperty("class", entry.className());
        String headText = head.toString();
        return headText.substring(0, headText.length() - 1) + ",\"fields\":" + entry.fieldsJson() + "}";
    }
}
