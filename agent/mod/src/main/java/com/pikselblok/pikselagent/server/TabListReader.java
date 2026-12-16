package com.pikselblok.pikselagent.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.server.mixin.PlayerTabOverlayAccessor;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;

/** Reads the tab list the way the player sees it. Client thread only. */
final class TabListReader {
    private static final Comparator<PlayerInfo> VISIBLE_ORDER = Comparator
            .comparing((PlayerInfo info) -> info.getGameMode() == GameType.SPECTATOR)
            .thenComparing(Comparator.comparingInt(PlayerInfo::getTabListOrder).reversed())
            .thenComparing(info -> info.getProfile().name().toLowerCase(Locale.ROOT));

    private TabListReader() {}

    static int listedPlayerCount(Minecraft minecraft) {
        return connection(minecraft).getListedOnlinePlayers().size();
    }

    static String headerText(Minecraft minecraft) {
        return plainText(((PlayerTabOverlayAccessor) tabOverlay(minecraft)).pikselblok$header());
    }

    static String footerText(Minecraft minecraft) {
        return plainText(((PlayerTabOverlayAccessor) tabOverlay(minecraft)).pikselblok$footer());
    }

    static JsonObject read(Minecraft minecraft, String nameContains, int limit) {
        ClientPacketListener connection = connection(minecraft);
        PlayerTabOverlay overlay = tabOverlay(minecraft);
        Set<UUID> listedIds = new HashSet<>();
        connection.getListedOnlinePlayers().forEach(info -> listedIds.add(info.getProfile().id()));
        List<PlayerInfo> everyone = new ArrayList<>(connection.getOnlinePlayers());
        everyone.sort(VISIBLE_ORDER);

        String needle = nameContains.toLowerCase(Locale.ROOT);
        JsonArray players = new JsonArray();
        int matched = 0;
        for (PlayerInfo info : everyone) {
            String shownName = PlainText.strip(overlay.getNameForDisplay(info).getString());
            boolean matches = needle.isEmpty()
                    || info.getProfile().name().toLowerCase(Locale.ROOT).contains(needle)
                    || shownName.toLowerCase(Locale.ROOT).contains(needle);
            if (!matches) {
                continue;
            }
            matched++;
            if (players.size() < limit) {
                players.add(describe(info, shownName, listedIds.contains(info.getProfile().id())));
            }
        }

        JsonObject result = new JsonObject();
        result.addProperty("total", everyone.size());
        result.addProperty("listed", listedIds.size());
        result.addProperty("matched", matched);
        result.addProperty("returned", players.size());
        result.addProperty("header", headerText(minecraft));
        result.addProperty("footer", footerText(minecraft));
        result.add("players", players);
        return result;
    }

    private static JsonObject describe(PlayerInfo info, String shownName, boolean listed) {
        JsonObject json = new JsonObject();
        json.addProperty("name", info.getProfile().name());
        json.addProperty("uuid", info.getProfile().id().toString());
        json.addProperty("displayName", shownName);
        json.addProperty("hasCustomDisplayName", info.getTabListDisplayName() != null);
        json.addProperty("latencyMillis", info.getLatency());
        json.addProperty("gameMode", info.getGameMode().name());
        json.addProperty("listed", listed);
        return json;
    }

    private static String plainText(Component component) {
        return component == null ? "" : PlainText.strip(component.getString());
    }

    private static PlayerTabOverlay tabOverlay(Minecraft minecraft) {
        return GameVersionBridge.tabList(minecraft);
    }

    private static ClientPacketListener connection(Minecraft minecraft) {
        ClientPacketListener connection = minecraft.getConnection();
        if (connection == null) {
            throw new IllegalStateException("not connected to a server");
        }
        return connection;
    }
}
