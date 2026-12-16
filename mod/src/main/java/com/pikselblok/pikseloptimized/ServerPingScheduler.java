package com.pikselblok.pikseloptimized;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.network.EventLoopGroupHolder;
import org.jspecify.annotations.Nullable;

/**
 * Re-pings every server in the list (not only the visible rows, as vanilla does): servers in the current tab
 * often, the rest rarely, so tab totals stay fresh without pinging hundreds of servers every few seconds.
 * Rows start from the cached last result (ServerStatusCache), so opening the screen shows counts at once.
 * One per screen: the screen's init() runs again on every resize, and a fresh scheduler would queue every server
 * a second time while the first round is still running.
 */
public final class ServerPingScheduler {
    /** Read by ConnectionMixin. Measured on 417 listed servers: live ones connect in at most ~1 s. */
    public static final int CONNECT_TIMEOUT_MILLIS = 3_000;

    private static final long SHOWN_INTERVAL_MILLIS = 15_000;
    private static final long HIDDEN_INTERVAL_MILLIS = 90_000;
    // Vanilla leaves a stalled status exchange in PINGING forever; we call it unreachable after this. Counted
    // from when the connection starts, never from submission: a queued ping that timed out would be queued again
    // while the first copy still waits, and the queue grows until every ping times out.
    private static final long TIMEOUT_MILLIS = 8_000;
    // Batches icon changes: each one would otherwise rewrite servers.dat (small now that icons live in their own files).
    private static final long SAVE_INTERVAL_MILLIS = 10_000;
    private static final long NOT_STARTED = Long.MAX_VALUE;
    // Connecting blocks the thread until it connects or CONNECT_TIMEOUT_MILLIS passes, so many threads.
    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(64, PingThread::new);

    /** Main thread only. Value: when the connection started, or NOT_STARTED while queued. */
    private final Map<ServerData, Long> inFlight = new IdentityHashMap<>();

    /** Main thread only. */
    private final Map<ServerData, Long> lastPingMillis = new IdentityHashMap<>();

    private boolean serversChanged;
    private long lastSaveMillis;

    /** Marks our ping threads so ConnectionMixin shortens the connect timeout for them and for nothing else. */
    private static final class PingThread extends Thread {
        PingThread(Runnable runnable) {
            super(runnable, "piksel-optimized-ping");
            setDaemon(true);
        }
    }

    public static boolean isPingThread() {
        return Thread.currentThread() instanceof PingThread;
    }

    private record DuePing(ServerData server, boolean shown, boolean wasUnreachable, int displayIndex) {}

    // Rows on screen first, top to bottom; servers that were down last time after the live ones.
    private static final Comparator<DuePing> PING_ORDER = Comparator.comparing((DuePing due) -> !due.shown())
            .thenComparing(DuePing::wasUnreachable)
            .thenComparingInt(DuePing::displayIndex);

    /** shownInDisplayOrder: the servers of the current tab and filters, top to bottom. */
    public void tick(Screen owner, ServerStatusPinger pinger, ServerList servers, List<ServerData> all,
            List<ServerData> shownInDisplayOrder) {
        long now = System.currentTimeMillis();
        List<ServerData> timedOut = new ArrayList<>();
        inFlight.forEach((server, startedMillis) -> {
            if (now - startedMillis >= TIMEOUT_MILLIS) {
                timedOut.add(server);
            }
        });
        timedOut.forEach(this::fail);
        Map<ServerData, Integer> displayIndex = new IdentityHashMap<>();
        for (int index = 0; index < shownInDisplayOrder.size(); index++) {
            displayIndex.put(shownInDisplayOrder.get(index), index);
        }
        List<DuePing> due = new ArrayList<>();
        for (ServerData server : all) {
            if (server.state() == ServerData.State.INITIAL) {
                showCachedResult(server);
            }
            Integer index = displayIndex.get(server);
            long interval = index != null ? SHOWN_INTERVAL_MILLIS : HIDDEN_INTERVAL_MILLIS;
            if (inFlight.containsKey(server) || now - lastPingMillis.getOrDefault(server, 0L) < interval) {
                continue;
            }
            due.add(new DuePing(
                    server,
                    index != null,
                    server.state() == ServerData.State.UNREACHABLE,
                    index == null ? Integer.MAX_VALUE : index));
        }
        due.sort(PING_ORDER);
        for (DuePing ping : due) {
            lastPingMillis.put(ping.server(), now);
            inFlight.put(ping.server(), NOT_STARTED);
            ping(owner, pinger, ping.server());
        }
        if (now - lastSaveMillis >= SAVE_INTERVAL_MILLIS) {
            lastSaveMillis = now;
            ServerStatusCache.saveIfChanged();
            PlayerHistory.saveIfChanged();
            // Only icons changed; skipping is better than overwriting a server another instance just added.
            if (serversChanged && !SharedServerList.changedByAnotherClient()) {
                serversChanged = false;
                servers.save();
            }
        }
    }

    /** Runs before the row is first drawn, so the vanilla row never starts its own ping. */
    private void showCachedResult(ServerData server) {
        long cachedPingMillis = ServerStatusCache.restore(server);
        if (cachedPingMillis > 0) {
            lastPingMillis.put(server, cachedPingMillis);
            return;
        }
        server.setState(ServerData.State.PINGING);
        // A fresh ServerData has null text fields; the vanilla row would crash drawing them.
        server.motd = CommonComponents.EMPTY;
        server.status = CommonComponents.EMPTY;
    }

    private void ping(Screen owner, ServerStatusPinger pinger, ServerData server) {
        Minecraft minecraft = Minecraft.getInstance();
        EXECUTOR.execute(() -> {
            // The screen was left (joined a server, closed the menu) while this waited in the queue.
            if (VersionedScreens.currentScreen(minecraft) != owner) {
                minecraft.execute(() -> {
                    inFlight.remove(server);
                    lastPingMillis.remove(server);
                });
                return;
            }
            long startedMillis = System.currentTimeMillis();
            minecraft.execute(() -> inFlight.replace(server, startedMillis));
            @Nullable Component previousMotd = server.motd;
            try {
                pinger.pingServer(
                                server,
                                () -> minecraft.execute(() -> serversChanged = true),
                                () -> minecraft.execute(() -> complete(server)),
                                EventLoopGroupHolder.remote(minecraft.options.useNativeTransport()));
            } catch (Exception exception) {
                // Netty rethrows a failed connect as a checked ConnectException without declaring it.
                minecraft.execute(() -> fail(server));
                return;
            }
            if (isTranslation(server.motd, "multiplayer.status.cannot_connect")) {
                // Unknown host: vanilla gives up without a connection, so no completion will ever come.
                minecraft.execute(() -> fail(server));
            } else if (previousMotd != null && isTranslation(server.motd, "multiplayer.status.pinging")) {
                // Vanilla shows "Pinging..." while waiting; keep the cached MOTD instead. The answer comes a
                // network round trip later, long after this line.
                server.motd = previousMotd;
            }
        });
    }

    private static boolean isTranslation(@Nullable Component text, String key) {
        return text != null && text.getContents() instanceof TranslatableContents translatable
                && translatable.getKey().equals(key);
    }

    private void complete(ServerData server) {
        inFlight.remove(server);
        // Always SUCCESSFUL: ViaFabricPlus joins any version, and INCOMPATIBLE makes the row show the
        // version text instead of the player count.
        server.setState(ServerData.State.SUCCESSFUL);
        long now = System.currentTimeMillis();
        ServerBrowser.recordPing(server, now);
        ServerStatusCache.record(server, now);
    }

    private void fail(ServerData server) {
        if (inFlight.remove(server) == null) {
            return;
        }
        server.setState(ServerData.State.UNREACHABLE);
        ServerStatusCache.record(server, System.currentTimeMillis());
    }
}
