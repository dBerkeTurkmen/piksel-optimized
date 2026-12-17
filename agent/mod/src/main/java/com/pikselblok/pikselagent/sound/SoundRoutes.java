package com.pikselblok.pikselagent.sound;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.ApiRequest;
import com.pikselblok.pikselagent.JsonSchema;
import com.pikselblok.pikselagent.RouteTable;
import com.pikselblok.pikselagent.events.EventLog;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;

/** Hearing: every sound the client plays, with where it came from relative to the player. */
public final class SoundRoutes {
    private static final int LOG_CAPACITY = 2000;
    private static final int DEFAULT_LIMIT = 100;
    private static final int MAX_LIMIT = 1000;

    private SoundRoutes() {}

    public static void register(RouteTable table, EventLog eventLog) {
        SoundLog soundLog = new SoundLog(LOG_CAPACITY);
        SoundHearing hearing = new SoundHearing(soundLog, eventLog);
        // The sound manager does not exist yet while mod initializers run.
        ClientLifecycleEvents.CLIENT_STARTED.register(
                minecraft -> SoundVersionBridge.addListener(minecraft.getSoundManager(), hearing));

        table.register("/sounds",
                "Sounds the client played after a sequence number, oldest first (the last " + LOG_CAPACITY
                        + " kept), from the same hook vanilla subtitles use, so it works with the game muted. Each:"
                        + " {sequence, epochMillis, id (e.g. minecraft:entity.zombie.ambient), category (hostile,"
                        + " neutral, player, block, weather, ambient, music, record, voice, ui, master), subtitle"
                        + " (when the sound has one, in the client language), x, y, z, distance (blocks from the"
                        + " player's eyes), direction (front, front-right, right, behind-right, behind, behind-left,"
                        + " left, front-left; self for sounds on the listener such as UI clicks), relativeYaw"
                        + " (degrees, positive = to the right), heightDifference (positive = above), volume, pitch,"
                        + " range (audible distance)}. Returns {sounds, nextSequence, latestSequence, missed}. To wait"
                        + " for sounds, long-poll /events with types=[\"sound\"] (rate-limited per sound id and area)"
                        + " instead of polling this route in a sleep loop.",
                JsonSchema.object()
                        .integer("afterSequence", "Return sounds with a higher sequence (default 0 = all kept; -1 = none, just report the latest position)", false)
                        .number("radius", "Only sounds at most this many blocks from the player (default no limit)", false)
                        .array("categories", "string", "Only these categories, e.g. [\"hostile\", \"player\"] (default all)", false)
                        .integer("limit", "Max sounds returned (default " + DEFAULT_LIMIT + ", max " + MAX_LIMIT + ")", false)
                        .build(),
                true,
                request -> readSounds(soundLog, request));
    }

    private static JsonObject readSounds(SoundLog soundLog, ApiRequest request) {
        long requestedAfter = request.optionalLong("afterSequence", 0);
        long afterSequence = requestedAfter < 0 ? soundLog.latestSequence() : requestedAfter;
        double radius = request.optionalDouble("radius", -1);
        int limit = request.optionalInt("limit", DEFAULT_LIMIT);
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new IllegalArgumentException("limit must be 1-" + MAX_LIMIT);
        }
        SoundLog.ReadResult result = soundLog.read(afterSequence, radius, parseCategories(request), limit);
        JsonArray soundsJson = new JsonArray();
        for (HeardSound sound : result.sounds()) {
            soundsJson.add(SoundJson.toJson(sound));
        }
        JsonObject response = new JsonObject();
        response.add("sounds", soundsJson);
        response.addProperty("nextSequence", result.nextSequence());
        response.addProperty("latestSequence", result.latestSequence());
        response.addProperty("missed", result.oldestSequence() > afterSequence + 1);
        return response;
    }

    private static Set<String> parseCategories(ApiRequest request) {
        Set<String> categories = new LinkedHashSet<>();
        if (!request.has("categories")) {
            return categories;
        }
        if (request.body().has("categories")) {
            request.body().getAsJsonArray("categories")
                    .forEach(element -> categories.add(element.getAsString().strip().toLowerCase(Locale.ROOT)));
        } else {
            for (String category : request.requiredString("categories").split(",")) {
                categories.add(category.strip().toLowerCase(Locale.ROOT));
            }
        }
        categories.removeIf(String::isEmpty);
        return categories;
    }
}
