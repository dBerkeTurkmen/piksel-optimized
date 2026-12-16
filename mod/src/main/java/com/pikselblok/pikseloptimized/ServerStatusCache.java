package com.pikselblok.pikseloptimized;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.protocol.status.ServerStatus;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Last ping results across screen openings and game restarts. Vanilla builds fresh ServerData every time the
 * multiplayer screen opens, so without this every row starts empty and waits for its ping.
 * Main thread only, except the file write.
 */
public final class ServerStatusCache {
    private static final Logger LOGGER = LoggerFactory.getLogger("piksel-optimized");
    private static final Path FILE = SharedServerList.DIRECTORY.resolve("status-cache.json");
    private static final Gson GSON = new Gson();
    private static final Type SNAPSHOT_MAP_TYPE = new TypeToken<Map<String, ServerStatusSnapshot>>() {}.getType();
    private static final long MAX_AGE_MILLIS = Duration.ofDays(14).toMillis();
    private static final ExecutorService FILE_WRITER = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "piksel-optimized-status-cache");
        thread.setDaemon(true);
        return thread;
    });
    private static final Map<String, ServerStatusSnapshot> SNAPSHOTS = new HashMap<>(readFile());
    private static boolean changed;

    private ServerStatusCache() {}

    /** Fills a fresh row from its last result; returns when that ping happened, or 0 when there is none. */
    public static long restore(ServerData server) {
        ServerStatusSnapshot snapshot = SNAPSHOTS.get(ServerBrowser.key(server));
        if (snapshot == null) {
            return 0;
        }
        server.motd = parseMotd(snapshot.motdJson());
        server.playerList = List.of();
        server.status = CommonComponents.EMPTY;
        if (!snapshot.reachable()) {
            server.setState(ServerData.State.UNREACHABLE);
            return snapshot.pingedAtMillis();
        }
        server.version = Component.literal(snapshot.version() == null ? "" : snapshot.version());
        server.protocol = snapshot.protocol();
        server.ping = snapshot.pingMillis();
        if (snapshot.hasPlayers()) {
            server.players = new ServerStatus.Players(snapshot.max(), snapshot.online(), List.of());
            server.status = ServerStatusPinger.formatPlayerCount(snapshot.online(), snapshot.max());
        }
        server.setState(ServerData.State.SUCCESSFUL);
        return snapshot.pingedAtMillis();
    }

    public static void record(ServerData server, long pingedAtMillis) {
        ServerStatus.@Nullable Players players = server.players;
        boolean reachable = server.state() != ServerData.State.UNREACHABLE;
        SNAPSHOTS.put(
                ServerBrowser.key(server),
                new ServerStatusSnapshot(
                        pingedAtMillis,
                        reachable,
                        motdJson(server.motd),
                        reachable && players != null,
                        players == null ? 0 : players.online(),
                        players == null ? 0 : players.max(),
                        server.version == null ? "" : server.version.getString(),
                        server.protocol,
                        server.ping));
        changed = true;
    }

    /** Writes off the main thread, merged with what the other instance wrote since. */
    public static void saveIfChanged() {
        if (!changed) {
            return;
        }
        changed = false;
        Map<String, ServerStatusSnapshot> ours = Map.copyOf(SNAPSHOTS);
        FILE_WRITER.execute(() -> writeFile(ours));
    }

    private static void writeFile(Map<String, ServerStatusSnapshot> ours) {
        long cutoffMillis = System.currentTimeMillis() - MAX_AGE_MILLIS;
        Map<String, ServerStatusSnapshot> merged =
                ServerStatusSnapshot.pingedSince(ServerStatusSnapshot.newestPerKey(readFile(), ours), cutoffMillis);
        try {
            Files.createDirectories(FILE.getParent());
            // A unique temp name: the other instance may be writing at the same moment.
            Path temp = Files.createTempFile(FILE.getParent(), "status-cache", ".tmp");
            Files.writeString(temp, GSON.toJson(merged, SNAPSHOT_MAP_TYPE), StandardCharsets.UTF_8);
            Files.move(temp, FILE, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException exception) {
            LOGGER.warn("Could not save the server status cache", exception);
        }
    }

    private static Map<String, ServerStatusSnapshot> readFile() {
        if (Files.notExists(FILE)) {
            return Map.of();
        }
        try {
            Map<String, ServerStatusSnapshot> snapshots =
                    GSON.fromJson(Files.readString(FILE, StandardCharsets.UTF_8), SNAPSHOT_MAP_TYPE);
            return snapshots == null ? Map.of() : snapshots;
        } catch (IOException | JsonParseException exception) {
            LOGGER.warn("Ignoring an unreadable server status cache", exception);
            return Map.of();
        }
    }

    private static String motdJson(@Nullable Component motd) {
        if (motd == null) {
            return "\"\"";
        }
        // Encoding fails only for MOTDs that need game registries (item hover text); plain text is a valid fallback.
        return ComponentSerialization.CODEC
                .encodeStart(JsonOps.INSTANCE, motd)
                .result()
                .map(JsonElement::toString)
                .orElseGet(() -> GSON.toJson(motd.getString()));
    }

    private static Component parseMotd(@Nullable String json) {
        if (json == null) {
            return CommonComponents.EMPTY;
        }
        try {
            return ComponentSerialization.CODEC
                    .parse(JsonOps.INSTANCE, JsonParser.parseString(json))
                    .result()
                    .orElse(CommonComponents.EMPTY);
        } catch (JsonParseException exception) {
            return CommonComponents.EMPTY;
        }
    }
}
