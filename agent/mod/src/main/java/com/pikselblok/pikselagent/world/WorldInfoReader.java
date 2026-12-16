package com.pikselblok.pikselagent.world;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;

/** Builds the JSON of {@code /world/info}. Client thread only. */
final class WorldInfoReader {
    private static final long TICKS_PER_DAY = 24000;

    private WorldInfoReader() {}

    static JsonObject read(Minecraft minecraft) {
        ClientLevel level = WorldAccess.requireLevel(minecraft);
        LocalPlayer player = WorldAccess.requirePlayer(minecraft);
        BlockPos feet = player.blockPosition();
        JsonObject json = new JsonObject();
        json.addProperty("dimension", level.dimension().identifier().toString());
        json.add("time", timeOf(level));
        json.add("weather", weatherOf(level, feet));
        json.addProperty("biome", level.getBiome(feet).getRegisteredName());
        JsonObject light = new JsonObject();
        light.addProperty("block", level.getBrightness(LightLayer.BLOCK, feet));
        light.addProperty("sky", level.getBrightness(LightLayer.SKY, feet));
        json.add("light", light);
        JsonObject chunk = new JsonObject();
        chunk.addProperty("x", SectionPos.blockToSectionCoord(feet.getX()));
        chunk.addProperty("z", SectionPos.blockToSectionCoord(feet.getZ()));
        chunk.addProperty("sectionY", SectionPos.blockToSectionCoord(feet.getY()));
        chunk.addProperty("loadedChunks", level.getChunkSource().getLoadedChunksCount());
        json.add("chunk", chunk);
        JsonObject position = new JsonObject();
        position.addProperty("x", feet.getX());
        position.addProperty("y", feet.getY());
        position.addProperty("z", feet.getZ());
        json.add("blockPosition", position);
        return json;
    }

    private static JsonObject timeOf(ClientLevel level) {
        JsonObject time = new JsonObject();
        time.addProperty("gameTimeTicks", level.getGameTime());
        boolean hasClock = GameVersionBridge.hasDayClock(level);
        time.addProperty("hasDayClock", hasClock);
        if (hasClock) {
            long clockTicks = GameVersionBridge.dayClockTicks(level);
            time.addProperty("clockTicks", clockTicks);
            time.addProperty("timeOfDayTicks", Math.floorMod(clockTicks, TICKS_PER_DAY));
            time.addProperty("day", Math.floorDiv(clockTicks, TICKS_PER_DAY));
        }
        return time;
    }

    private static JsonObject weatherOf(ClientLevel level, BlockPos feet) {
        JsonObject weather = new JsonObject();
        weather.addProperty("canHaveWeather", level.canHaveWeather());
        weather.addProperty("raining", level.isRaining());
        weather.addProperty("thundering", level.isThundering());
        weather.addProperty("rainLevel", level.getRainLevel(1.0F));
        weather.addProperty("thunderLevel", level.getThunderLevel(1.0F));
        weather.addProperty("precipitationAtPlayer", GameVersionBridge.precipitationAt(level, feet).name().toLowerCase(Locale.ROOT));
        return weather;
    }
}
