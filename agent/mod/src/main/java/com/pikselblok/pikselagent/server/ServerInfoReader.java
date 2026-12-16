package com.pikselblok.pikselagent.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import java.net.SocketAddress;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.resources.Identifier;
import net.minecraft.world.TickRateManager;
import net.minecraft.world.level.storage.LevelData;
import org.jspecify.annotations.Nullable;

/** Builds the /server/info answer. Client thread only. */
final class ServerInfoReader {
    private static final long TICKS_PER_DAY = 24000;

    private ServerInfoReader() {}

    static JsonObject read(Minecraft minecraft) {
        ClientPacketListener connection = minecraft.getConnection();
        ClientLevel level = minecraft.level;
        if (connection == null || level == null) {
            throw new IllegalStateException("not connected to a world or server");
        }
        ServerData serverData = minecraft.getCurrentServer();
        ServerSessionFacts facts = ServerSessionFacts.instance();
        JsonObject info = new JsonObject();
        info.addProperty("mode", mode(minecraft, serverData));
        info.addProperty("address", serverData == null ? null : serverData.ip);
        info.addProperty("serverListName", serverData == null ? null : serverData.name);
        SocketAddress remoteAddress = connection.getConnection().getRemoteAddress();
        info.addProperty("remoteAddress", String.valueOf(remoteAddress));
        info.addProperty("brand", connection.serverBrand());
        info.add("clientVersion", version(SharedConstants.getCurrentVersion().name(), SharedConstants.getProtocolVersion()));
        info.add("serverListStatus", serverData == null ? null : serverListStatus(serverData));
        info.addProperty("motdFromServerDataPacket", facts.motdFromServerDataPacket());
        info.addProperty("maximumPlayersFromLoginPacket", unknownToNull(facts.maximumPlayersFromLogin()));
        info.addProperty("tabListPlayerCount", connection.getListedOnlinePlayers().size());
        info.addProperty("viewDistanceChunks", unknownToNull(facts.serverViewDistanceChunks()));
        info.addProperty("simulationDistanceChunks", unknownToNull(facts.serverSimulationDistanceChunks()));
        info.addProperty("clientRenderDistanceChunks", minecraft.options.getEffectiveRenderDistance());
        info.add("tickRate", tickRate(level.tickRateManager()));
        info.add("difficulty", difficulty(level.getLevelData()));
        info.add("time", time(level));
        info.addProperty("dimension", level.dimension().identifier().toString());
        info.add("dimensionsOnServer", strings(facts.dimensionsOnServer()));
        info.addProperty("enforcesSecureChat", facts.enforcesSecureChat());
        info.addProperty("onlineMode", facts.onlineMode());
        info.addProperty("reducedDebugInfo", facts.reducedDebugInfo());
        info.add("pluginChannels", pluginChannels());
        info.add("resourcePacks", resourcePacks(serverData));
        info.addProperty("lastTransferTarget", facts.lastTransferTarget());
        return info;
    }

    static @Nullable String currentServerAddress(Minecraft minecraft) {
        ServerData serverData = minecraft.getCurrentServer();
        return serverData == null || serverData.isLan() ? null : serverData.ip;
    }

    private static String mode(Minecraft minecraft, @Nullable ServerData serverData) {
        if (minecraft.hasSingleplayerServer()) {
            return "singleplayer";
        }
        return serverData != null && serverData.isLan() ? "lan" : "multiplayer";
    }

    private static @Nullable Integer unknownToNull(int value) {
        return value == ServerSessionFacts.UNKNOWN ? null : value;
    }

    private static JsonObject version(String name, int protocol) {
        JsonObject json = new JsonObject();
        json.addProperty("name", name);
        json.addProperty("protocol", protocol);
        return json;
    }

    // Filled only when the server list screen has pinged this entry; online/max stay null otherwise.
    private static JsonObject serverListStatus(ServerData serverData) {
        JsonObject json = new JsonObject();
        json.addProperty("state", serverData.state().name());
        json.addProperty("motd", serverData.motd == null ? null : PlainText.strip(serverData.motd.getString()));
        json.addProperty("online", serverData.players == null ? null : serverData.players.online());
        json.addProperty("maximum", serverData.players == null ? null : serverData.players.max());
        json.addProperty("versionName", serverData.version == null ? null : PlainText.strip(serverData.version.getString()));
        json.addProperty("protocol", serverData.protocol);
        json.addProperty("pingMillis", serverData.ping);
        return json;
    }

    private static JsonObject tickRate(TickRateManager manager) {
        JsonObject json = new JsonObject();
        json.addProperty("ticksPerSecond", manager.tickrate());
        json.addProperty("millisecondsPerTick", manager.millisecondsPerTick());
        json.addProperty("frozen", manager.isFrozen());
        return json;
    }

    private static JsonObject difficulty(LevelData levelData) {
        JsonObject json = new JsonObject();
        json.addProperty("name", levelData.getDifficulty().name());
        json.addProperty("locked", levelData.isDifficultyLocked());
        json.addProperty("hardcore", levelData.isHardcore());
        return json;
    }

    private static JsonObject time(ClientLevel level) {
        long clockTicks = GameVersionBridge.dayClockTicks(level);
        JsonObject json = new JsonObject();
        json.addProperty("gameTicks", level.getLevelData().getGameTime());
        json.addProperty("clockTicks", clockTicks);
        json.addProperty("day", Math.floorDiv(clockTicks, TICKS_PER_DAY));
        json.addProperty("timeOfDayTicks", Math.floorMod(clockTicks, TICKS_PER_DAY));
        return json;
    }

    // Channels the server announced via minecraft:register; plugins and anticheats often show up here.
    private static JsonArray pluginChannels() {
        try {
            return strings(ClientPlayNetworking.getSendable().stream().map(Identifier::toString).sorted().toList());
        } catch (IllegalStateException notInPlayPhase) {
            return new JsonArray();
        }
    }

    private static JsonObject resourcePacks(@Nullable ServerData serverData) {
        JsonObject json = new JsonObject();
        json.addProperty("clientPolicyForThisServer", serverData == null ? null : serverData.getResourcePackStatus().name());
        JsonArray offers = new JsonArray();
        for (ServerSessionFacts.ResourcePackOffer offer : ServerSessionFacts.instance().resourcePackOffers()) {
            JsonObject entry = new JsonObject();
            entry.addProperty("url", offer.url());
            entry.addProperty("required", offer.required());
            entry.addProperty("prompt", offer.promptText());
            offers.add(entry);
        }
        json.add("offeredByServer", offers);
        return json;
    }

    private static JsonArray strings(List<String> values) {
        JsonArray array = new JsonArray();
        values.forEach(array::add);
        return array;
    }
}
