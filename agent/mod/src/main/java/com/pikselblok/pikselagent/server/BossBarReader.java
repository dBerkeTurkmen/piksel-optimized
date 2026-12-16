package com.pikselblok.pikselagent.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.server.mixin.BossHealthOverlayAccessor;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.LerpingBossEvent;

/** Reads the boss bars currently on screen. Client thread only. */
final class BossBarReader {
    private BossBarReader() {}

    static JsonArray read(Minecraft minecraft) {
        JsonArray bars = new JsonArray();
        for (LerpingBossEvent bar : events(minecraft)) {
            JsonObject json = new JsonObject();
            json.addProperty("id", bar.getId().toString());
            json.addProperty("name", PlainText.strip(bar.getName().getString()));
            json.addProperty("progress", bar.getProgress());
            json.addProperty("color", bar.getColor().getName());
            json.addProperty("overlay", bar.getOverlay().getName());
            json.addProperty("darkensScreen", bar.shouldDarkenScreen());
            json.addProperty("playsBossMusic", bar.shouldPlayBossMusic());
            json.addProperty("createsWorldFog", bar.shouldCreateWorldFog());
            bars.add(json);
        }
        return bars;
    }

    static List<String> names(Minecraft minecraft) {
        List<String> names = new ArrayList<>();
        for (LerpingBossEvent bar : events(minecraft)) {
            names.add(PlainText.strip(bar.getName().getString()));
        }
        return names;
    }

    private static List<LerpingBossEvent> events(Minecraft minecraft) {
        BossHealthOverlayAccessor overlay = (BossHealthOverlayAccessor) GameVersionBridge.bossOverlay(minecraft);
        return new ArrayList<>(overlay.pikselblok$events().values());
    }
}
