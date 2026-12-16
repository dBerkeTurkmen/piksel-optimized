package com.pikselblok.pikselagent.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.ClientThread;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import org.jspecify.annotations.Nullable;

/** Gathers every player-count source for /players/count: game state on the client thread, the ping off it. */
final class PlayerCountCollector {
    private record ScreenSnapshot(
            int tabListSize,
            @Nullable String address,
            @Nullable Integer serverListOnline,
            @Nullable Integer serverListMaximum,
            List<PlayerCountReport.TextSource> textSources) {}

    private PlayerCountCollector() {}

    private record ResolvedPing(@Nullable Integer online, @Nullable Integer maximum, boolean fresh, String status) {}

    static JsonObject collect(boolean pingFreshly, long pingTimeoutMillis) {
        ScreenSnapshot snapshot = ClientThread.call(() -> snapshot(Minecraft.getInstance()));
        ResolvedPing ping = resolvePing(snapshot, pingFreshly, pingTimeoutMillis);
        JsonObject result = new JsonObject();
        PlayerCountReport.Report report = PlayerCountReport.build(
                snapshot.tabListSize(), ping.online(), ping.maximum(), ping.fresh(), snapshot.textSources());
        result.addProperty("pingStatus", ping.status());
        result.addProperty("subServerEstimate", report.subServerEstimate());
        result.addProperty("networkEstimate", report.networkEstimate());
        result.addProperty("note", report.note());
        JsonArray sources = new JsonArray();
        for (PlayerCountReport.SourceCount source : report.sources()) {
            JsonObject json = new JsonObject();
            json.addProperty("source", source.source());
            json.addProperty("online", source.online());
            json.addProperty("maximum", source.maximum());
            json.addProperty("evidence", source.evidence());
            json.addProperty("interpretation", source.interpretation());
            sources.add(json);
        }
        result.add("sources", sources);
        return result;
    }

    private static ResolvedPing resolvePing(ScreenSnapshot snapshot, boolean pingFreshly, long pingTimeoutMillis) {
        String address = snapshot.address();
        if (address == null) {
            return new ResolvedPing(null, null, false, "singleplayer or LAN: no server list ping");
        }
        String failure = null;
        if (pingFreshly) {
            try {
                ServerPinger.PingResult fresh = ServerPinger.ping(address, pingTimeoutMillis);
                return new ResolvedPing(fresh.online(), fresh.maximum(), true, "fresh ping");
            } catch (IllegalStateException | IllegalArgumentException exception) {
                failure = "fresh ping failed: " + exception.getMessage() + "; ";
            }
        }
        ServerPinger.PingResult cached = ServerPinger.lastResult(address);
        if (cached != null) {
            return new ResolvedPing(cached.online(), cached.maximum(), false, (failure == null ? "" : failure) + "cached ping");
        }
        if (snapshot.serverListOnline() != null) {
            return new ResolvedPing(
                    snapshot.serverListOnline(),
                    snapshot.serverListMaximum(),
                    false,
                    (failure == null ? "" : failure) + "server list screen ping, age unknown");
        }
        return new ResolvedPing(null, null, false, (failure == null ? "" : failure) + "no ping data");
    }

    private static ScreenSnapshot snapshot(Minecraft minecraft) {
        List<PlayerCountReport.TextSource> textSources = new ArrayList<>();
        textSources.add(new PlayerCountReport.TextSource("tab_header", PlainText.nonBlankLines(TabListReader.headerText(minecraft))));
        textSources.add(new PlayerCountReport.TextSource("tab_footer", PlainText.nonBlankLines(TabListReader.footerText(minecraft))));
        textSources.add(new PlayerCountReport.TextSource("sidebar", sidebarSearchLines(minecraft)));
        textSources.add(new PlayerCountReport.TextSource("boss_bar", BossBarReader.names(minecraft)));
        ServerData serverData = minecraft.getCurrentServer();
        boolean hasListPing = serverData != null && serverData.players != null;
        return new ScreenSnapshot(
                TabListReader.listedPlayerCount(minecraft),
                ServerInfoReader.currentServerAddress(minecraft),
                hasListPing ? serverData.players.online() : null,
                hasListPing ? serverData.players.max() : null,
                textSources);
    }

    // A line like "Oyuncu" with the score 45 shown beside it reads as "Oyuncu 45".
    private static List<String> sidebarSearchLines(Minecraft minecraft) {
        ScoreboardReader.Sidebar sidebar = ScoreboardReader.sidebar(minecraft);
        if (sidebar == null) {
            return List.of();
        }
        List<String> lines = new ArrayList<>();
        lines.add(sidebar.title());
        for (ScoreboardReader.SidebarLine line : sidebar.lines()) {
            boolean textHasDigit = line.text().chars().anyMatch(Character::isDigit);
            lines.add(textHasDigit || line.shownValue().isEmpty() ? line.text() : line.text() + " " + line.shownValue());
        }
        return lines;
    }
}
