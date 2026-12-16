package com.pikselblok.pikselagent.server;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.ClientThread;
import java.net.UnknownHostException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.status.ServerStatus;
import net.minecraft.server.network.EventLoopGroupHolder;
import org.jspecify.annotations.Nullable;

/** Server-list status ping of any address, run on the calling (HTTP worker) thread. Results are cached per address. */
final class ServerPinger {
    record PingedPlayer(String name, String uuid) {}

    /**
     * @param online null when the server hides its player counts
     * @param latencyMillis -1 when the status arrived but the pong did not
     */
    record PingResult(
            String address,
            @Nullable Integer online,
            @Nullable Integer maximum,
            List<PingedPlayer> sample,
            String versionName,
            int protocol,
            String motd,
            long latencyMillis,
            long measuredAtEpochMillis) {}

    private static final String CANNOT_CONNECT_KEY = "multiplayer.status.cannot_connect";
    private static final long POLL_MILLIS = 50;
    private static final Map<String, PingResult> LAST_RESULT_BY_ADDRESS = new ConcurrentHashMap<>();

    private ServerPinger() {}

    static PingResult ping(String address, long timeoutMillis) {
        ServerData data = new ServerData("agent-ping", address, ServerData.Type.OTHER);
        CountDownLatch statusReceived = new CountDownLatch(1);
        CountDownLatch pongReceived = new CountDownLatch(1);
        // A private pinger: ServerStatusPinger keeps its connections in a plain list that only one thread may touch.
        ServerStatusPinger pinger = new ServerStatusPinger();
        EventLoopGroupHolder eventLoops =
                EventLoopGroupHolder.remote(ClientThread.call(() -> Minecraft.getInstance().options.useNativeTransport()));
        try {
            pinger.pingServer(data, statusReceived::countDown, pongReceived::countDown, eventLoops);
            waitForPong(pinger, data, pongReceived, timeoutMillis);
        } catch (UnknownHostException exception) {
            throw new IllegalArgumentException("unknown host in address " + address, exception);
        } finally {
            pinger.removeAll();
        }
        if (statusReceived.getCount() > 0) {
            throw new IllegalStateException("no status response from " + address + " within " + timeoutMillis + " ms");
        }
        PingResult result = describe(address, data, pongReceived.getCount() == 0);
        LAST_RESULT_BY_ADDRESS.put(cacheKey(address), result);
        return result;
    }

    static @Nullable PingResult lastResult(String address) {
        return LAST_RESULT_BY_ADDRESS.get(cacheKey(address));
    }

    static JsonObject toJson(PingResult result, boolean fresh) {
        JsonObject json = new JsonObject();
        json.addProperty("address", result.address());
        json.addProperty("fresh", fresh);
        json.addProperty("ageMillis", System.currentTimeMillis() - result.measuredAtEpochMillis());
        json.addProperty("online", result.online());
        json.addProperty("maximum", result.maximum());
        JsonArray sample = new JsonArray();
        for (PingedPlayer player : result.sample()) {
            JsonObject entry = new JsonObject();
            entry.addProperty("name", player.name());
            entry.addProperty("uuid", player.uuid());
            sample.add(entry);
        }
        json.add("sample", sample);
        json.addProperty("versionName", result.versionName());
        json.addProperty("protocol", result.protocol());
        json.addProperty("motd", result.motd());
        json.addProperty("latencyMillis", result.latencyMillis());
        return json;
    }

    private static void waitForPong(
            ServerStatusPinger pinger, ServerData data, CountDownLatch pongReceived, long timeoutMillis) {
        long deadlineNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        try {
            while (System.nanoTime() < deadlineNanos) {
                if (pongReceived.await(POLL_MILLIS, TimeUnit.MILLISECONDS)) {
                    return;
                }
                pinger.tick();
                // ServerData.motd stays null until the status response (or a failure) arrives.
                Component motd = data.motd;
                if (motd != null
                        && motd.getContents() instanceof TranslatableContents contents
                        && contents.getKey().equals(CANNOT_CONNECT_KEY)) {
                    throw new IllegalStateException("could not connect to " + data.ip);
                }
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted while pinging " + data.ip, exception);
        }
    }

    private static PingResult describe(String address, ServerData data, boolean pongArrived) {
        ServerStatus.Players players = data.players;
        List<PingedPlayer> sample = players == null
                ? List.of()
                : players.sample().stream()
                        .map(player -> new PingedPlayer(player.name(), player.id().toString()))
                        .toList();
        return new PingResult(
                address,
                players == null ? null : players.online(),
                players == null ? null : players.max(),
                sample,
                PlainText.strip(data.version.getString()),
                data.protocol,
                data.motd == null ? "" : PlainText.strip(data.motd.getString()),
                pongArrived ? data.ping : -1,
                System.currentTimeMillis());
    }

    private static String cacheKey(String address) {
        return address.strip().toLowerCase(Locale.ROOT);
    }
}
