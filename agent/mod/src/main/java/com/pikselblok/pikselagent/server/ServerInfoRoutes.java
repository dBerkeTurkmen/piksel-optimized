package com.pikselblok.pikselagent.server;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.ApiRequest;
import com.pikselblok.pikselagent.ClientThread;
import com.pikselblok.pikselagent.JsonSchema;
import com.pikselblok.pikselagent.RouteTable;
import net.minecraft.client.Minecraft;

public final class ServerInfoRoutes {
    private static final long DEFAULT_PING_TIMEOUT_MILLIS = 3000;
    private static final long MAXIMUM_PING_TIMEOUT_MILLIS = 15000;
    private static final int DEFAULT_TAB_LIST_LIMIT = 200;
    private static final int MAXIMUM_TAB_LIST_LIMIT = 2000;

    private ServerInfoRoutes() {}

    public static void register(RouteTable table) {
        ServerSessionFacts.startListening();
        Minecraft minecraft = Minecraft.getInstance();

        table.register("/server/info",
                "Facts about the server the client is connected to: address and server-list name, brand (e.g. "
                        + "\"Folia\", \"Velocity\"), client protocol, server-list status if the multiplayer screen "
                        + "pinged it, MOTD from the server-data packet, max players from the login packet, tab list "
                        + "size, server view/simulation distance (chunks), tick rate (ticks per second, frozen flag), "
                        + "difficulty, world time (ticks; 24000 per day), dimension, plugin channels the server "
                        + "registered (often reveal plugins and anticheats), resource pack offers, enforce-secure-chat "
                        + "flag, last transfer target. Values the server never sent are null. Fails when not in a "
                        + "world. For live online/max counts use /server/ping or /players/count.",
                JsonSchema.empty(), true,
                request -> ClientThread.call(() -> ServerInfoReader.read(minecraft)));

        table.register("/server/ping",
                "Server-list status ping, run now over a separate connection (does not disturb the current one): "
                        + "online/max players, player name sample (servers usually cap it at a few names, and may "
                        + "send fake ones), version name and protocol, plain-text MOTD and round-trip latency in "
                        + "milliseconds. Defaults to the server you are connected to. Big networks answer with the "
                        + "network-wide total rather than the count of one sub-server, and may fake, cap or hide it "
                        + "(online is then null). Fails with an error on timeout or connection refusal.",
                JsonSchema.object()
                        .string("address", "host or host:port to ping; default is the current server", false)
                        .integer("timeoutMillis", "Give up after this long, default " + DEFAULT_PING_TIMEOUT_MILLIS
                                + ", maximum " + MAXIMUM_PING_TIMEOUT_MILLIS, false)
                        .build(),
                true,
                ServerInfoRoutes::ping);

        table.register("/tablist",
                "The tab list as the player sees it: every player (name, UUID, displayName with team prefix/suffix "
                        + "as rendered, latencyMillis, gameMode, listed flag), plus the plain-text header and footer "
                        + "(servers often put network name, ranks, online counts and TPS there). total counts all "
                        + "entries, listed only those actually shown, matched those passing the filter. Servers may "
                        + "add fake or NPC entries.",
                JsonSchema.object()
                        .string("nameContains", "Case-insensitive substring of the player name or displayed name", false)
                        .integer("limit", "Maximum players returned, default " + DEFAULT_TAB_LIST_LIMIT
                                + ", maximum " + MAXIMUM_TAB_LIST_LIMIT, false)
                        .build(),
                true,
                request -> ClientThread.call(() -> TabListReader.read(
                        minecraft,
                        request.optionalString("nameContains", ""),
                        clamp(request.optionalInt("limit", DEFAULT_TAB_LIST_LIMIT), 1, MAXIMUM_TAB_LIST_LIMIT))));

        table.register("/scoreboard",
                "Scoreboard display slots with the text the player sees. sidebar: objective title and up to 15 "
                        + "lines in on-screen order (highest score first), each with text (team prefix/suffix "
                        + "applied), raw value and shownValue (after the objective's number format; empty when the "
                        + "score is hidden). Many servers keep player counts, balance and rank here. list and "
                        + "belowName: objective plus its top 10 entries. sidebar is null when none is shown.",
                JsonSchema.empty(), true,
                request -> ClientThread.call(() -> ScoreboardReader.read(minecraft)));

        table.register("/bossbars",
                "Boss bars currently on screen: id, plain-text name, progress (0..1, as drawn), colour "
                        + "(pink, blue, red, green, yellow, purple, white), overlay (progress or notched_6/10/12/20) "
                        + "and the darken-screen, boss-music and fog flags. Servers use them for announcements and "
                        + "event timers.",
                JsonSchema.empty(), true,
                request -> {
                    JsonObject result = new JsonObject();
                    result.add("bossBars", ClientThread.call(() -> BossBarReader.read(minecraft)));
                    return result;
                });

        table.register("/players/count",
                "How many players are online, from every source at once: tab list size, a server-list ping, and "
                        + "numbers parsed from the tab header/footer, sidebar and boss bar text (English and "
                        + "Turkish patterns such as \"Online: 123\", \"123 oyuncu\", \"45/100\"). Each source has its "
                        + "value, the matched text and an interpretation of whether it is probably this sub-server "
                        + "or the whole network. subServerEstimate is the tab list size; networkEstimate is the "
                        + "largest other count above it (null if none). Estimates are heuristics: read the sources.",
                JsonSchema.object()
                        .bool("ping", "Ping the server now for a fresh count, default true; false uses the cached or "
                                + "server-list ping", false)
                        .integer("pingTimeoutMillis", "Ping timeout, default " + DEFAULT_PING_TIMEOUT_MILLIS
                                + ", maximum " + MAXIMUM_PING_TIMEOUT_MILLIS, false)
                        .build(),
                true,
                request -> PlayerCountCollector.collect(
                        request.optionalBoolean("ping", true), pingTimeout(request, "pingTimeoutMillis")));
    }

    private static JsonObject ping(ApiRequest request) {
        String address = request.has("address")
                ? request.requiredString("address").strip()
                : ClientThread.call(() -> ServerInfoReader.currentServerAddress(Minecraft.getInstance()));
        if (address == null || address.isEmpty()) {
            throw new IllegalStateException("not connected to a multiplayer server: pass an address");
        }
        return ServerPinger.toJson(ServerPinger.ping(address, pingTimeout(request, "timeoutMillis")), true);
    }

    private static long pingTimeout(ApiRequest request, String parameterName) {
        return clamp(request.optionalLong(parameterName, DEFAULT_PING_TIMEOUT_MILLIS), 1, MAXIMUM_PING_TIMEOUT_MILLIS);
    }

    private static int clamp(int value, int minimum, int maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static long clamp(long value, long minimum, long maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }
}
