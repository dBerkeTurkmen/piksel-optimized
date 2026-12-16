package com.pikselblok.pikselagent.packets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

class PacketRecorderTest {
    @Test
    void replacesOversizedFieldJsonWithValidPreview() {
        String oversized = "{\"text\":\"" + "x".repeat(PacketRecorder.MAX_FIELDS_JSON_CHARS) + "\"}";
        String capped = PacketRecorder.capFieldsJson(oversized);
        JsonObject json = new Gson().fromJson(capped, JsonObject.class);
        assertEquals(oversized.length(), json.get("truncatedChars").getAsInt());
        assertTrue(capped.length() < PacketRecorder.MAX_FIELDS_JSON_CHARS);
        assertEquals("{}", PacketRecorder.capFieldsJson("{}"));
    }
}
