package com.pikselblok.pikselagent.reflex;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayDeque;

/** The last reflex actions, so the planner can see what happened between its turns. */
final class ReflexLog {
    private static final int KEPT_ENTRIES = 50;

    private final ArrayDeque<JsonObject> entries = new ArrayDeque<>();
    private long sequence;

    synchronized void add(String text) {
        JsonObject entry = new JsonObject();
        entry.addProperty("sequence", ++sequence);
        entry.addProperty("epochMillis", System.currentTimeMillis());
        entry.addProperty("text", text);
        entries.addLast(entry);
        if (entries.size() > KEPT_ENTRIES) {
            entries.removeFirst();
        }
    }

    synchronized JsonArray after(long afterSequence) {
        JsonArray result = new JsonArray();
        for (JsonObject entry : entries) {
            if (entry.get("sequence").getAsLong() > afterSequence) {
                result.add(entry);
            }
        }
        return result;
    }
}
