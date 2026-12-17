package com.pikselblok.pikselagent.sound;

import com.google.gson.JsonObject;

final class SoundJson {
    private SoundJson() {}

    static JsonObject toJson(HeardSound sound) {
        JsonObject json = new JsonObject();
        json.addProperty("sequence", sound.sequence());
        json.addProperty("epochMillis", sound.epochMillis());
        json.addProperty("id", sound.id());
        json.addProperty("category", sound.category());
        if (sound.subtitle() != null) {
            json.addProperty("subtitle", sound.subtitle());
        }
        json.addProperty("x", round(sound.x()));
        json.addProperty("y", round(sound.y()));
        json.addProperty("z", round(sound.z()));
        json.addProperty("distance", round(sound.distance()));
        json.addProperty("direction", sound.direction());
        json.addProperty("relativeYaw", Math.round(sound.relativeYawDegrees()));
        json.addProperty("heightDifference", round(sound.heightDifference()));
        json.addProperty("volume", round(sound.volume()));
        json.addProperty("pitch", round(sound.pitch()));
        json.addProperty("range", round(sound.range()));
        if (sound.relativeToListener()) {
            json.addProperty("relativeToListener", true);
        }
        if (sound.looping()) {
            json.addProperty("looping", true);
        }
        return json;
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
