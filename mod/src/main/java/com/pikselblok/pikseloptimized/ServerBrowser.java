package com.pikselblok.pikseloptimized;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;
import net.minecraft.SharedConstants;
import net.minecraft.client.multiplayer.ServerData;
import org.jspecify.annotations.Nullable;

/** Shared browser state and the filter and sort rules of the server list. Main thread only. */
public final class ServerBrowser {
    public static final BrowserConfig CONFIG = BrowserConfig.load();
    public static String search = "";

    // Survive screen reopenings so the change arrows keep meaning across visits in one game session.
    private static final Map<String, Integer> LAST_ONLINE = new HashMap<>();
    private static final Map<String, Integer> LAST_DELTA = new HashMap<>();

    private record CachedFacts(List<Object> inputs, ServerFacts facts) {}

    // Weak: every screen opening loads fresh ServerData objects.
    private static final Map<ServerData, CachedFacts> FACTS = new WeakHashMap<>();

    public static final MinecraftVersion NATIVE_VERSION =
            Objects.requireNonNull(MinecraftVersion.parse(SharedConstants.getCurrentVersion().name()));

    private ServerBrowser() {}

    public static String key(ServerData server) {
        return server.ip.trim().toLowerCase(Locale.ROOT);
    }

    public static ServerFacts facts(ServerData server) {
        String motd = server.motd == null ? "" : server.motd.getString();
        String version = server.version == null ? "" : server.version.getString();
        int online = server.players == null ? -1 : server.players.online();
        int max = server.players == null ? 0 : server.players.max();
        List<Object> inputs = List.of(server.name, server.ip, motd, version, online, max);
        CachedFacts cached = FACTS.get(server);
        if (cached == null || !cached.inputs().equals(inputs)) {
            cached = new CachedFacts(
                    inputs, ServerFacts.derive(ServerCatalog.BUNDLED, server.name, server.ip, motd, version, online, max));
            FACTS.put(server, cached);
        }
        return cached.facts();
    }

    public static ServerCategory categoryOf(ServerData server) {
        ServerCategory override = CONFIG.categoryOverrides.get(key(server));
        return override != null ? override : facts(server).detectedCategory();
    }

    public static boolean isFavorite(ServerData server) {
        return CONFIG.favorites.contains(key(server));
    }

    /** Online players, or -1 when the last ping did not succeed or the count is obviously fake. */
    public static int onlinePlayers(ServerData server) {
        ServerData.State state = server.state();
        boolean answered = state == ServerData.State.SUCCESSFUL || state == ServerData.State.INCOMPATIBLE;
        if (!answered || server.players == null) {
            return -1;
        }
        int online = server.players.online();
        return PlayerCountFormat.isPlausible(online, server.players.max()) ? online : -1;
    }

    public static boolean isJoinable(ServerData server) {
        VersionRange versions = facts(server).versions();
        return versions == null || versions.acceptsClient(NATIVE_VERSION, ViaFabricPlusBridge.newestVersionIfLoaded());
    }

    public static boolean isInTab(ServerData server, BrowserTab tab) {
        return switch (tab) {
            case ALL -> true;
            case REGION -> categoryOf(server) == CONFIG.region;
            case LOCAL -> categoryOf(server) == ServerCategory.LOCAL;
            case FAVORITES -> isFavorite(server);
            case RECENT -> CONFIG.recentlyPlayed.contains(key(server));
        };
    }

    /** Players in the tab; suspicious servers do not count, their numbers are the lie. */
    public static int tabTotal(Collection<ServerData> servers, BrowserTab tab) {
        int total = 0;
        for (ServerData server : servers) {
            if (isInTab(server, tab) && facts(server).warning() == null) {
                total += Math.max(0, onlinePlayers(server));
            }
        }
        return total;
    }

    /** Players in the region; suspicious servers do not count. */
    public static int regionTotal(Collection<ServerData> servers, ServerCategory region) {
        int total = 0;
        for (ServerData server : servers) {
            if (categoryOf(server) == region && facts(server).warning() == null) {
                total += Math.max(0, onlinePlayers(server));
            }
        }
        return total;
    }

    /** The list name as shown: a "[DE]" region prefix becomes the row's tag instead. */
    public static String displayName(ServerData server) {
        return CategoryDetector.withoutRegionPrefix(server.name);
    }

    /** Every filter except the game mode, so the mode menu can count what each mode would show. */
    public static boolean passesFiltersExceptMode(ServerData server) {
        if (!isInTab(server, CONFIG.tab)) {
            return false;
        }
        if (CONFIG.hideOffline && server.state() == ServerData.State.UNREACHABLE) {
            return false;
        }
        if (!CONFIG.showSuspicious && facts(server).warning() != null && !isFavorite(server)) {
            return false;
        }
        if (CONFIG.hideFull && server.players != null && server.players.max() > 0
                && server.players.online() >= server.players.max()) {
            return false;
        }
        if (CONFIG.onlyJoinable && !isJoinable(server)) {
            return false;
        }
        return facts(server).matchesSearch(search);
    }

    public static boolean isShown(ServerData server) {
        GameMode mode = CONFIG.modeFilter;
        return passesFiltersExceptMode(server) && (mode == null || facts(server).modes().contains(mode));
    }

    private static Comparator<ServerData> comparator(SortMode sort, long nowMillis) {
        return switch (sort) {
            case PLAYERS -> Comparator.comparingInt((ServerData server) -> onlinePlayers(server)).reversed();
            case RISING -> Comparator.comparingInt((ServerData server) -> risingScore(server, nowMillis)).reversed()
                    .thenComparing(Comparator.comparingInt((ServerData server) -> onlinePlayers(server)).reversed());
            case PING -> Comparator.comparingLong(
                    (ServerData server) -> onlinePlayers(server) < 0 ? Long.MAX_VALUE : server.ping);
            case NAME -> Comparator.comparing((ServerData server) -> displayName(server).toLowerCase(Locale.ROOT));
            case MANUAL -> (left, right) -> 0;
        };
    }

    private static int risingScore(ServerData server, long nowMillis) {
        Integer trend = PlayerHistory.trend(key(server), nowMillis);
        return trend == null ? Integer.MIN_VALUE + 1 : trend;
    }

    /** The servers to show, in display order; the Recent tab keeps the order they were joined in. */
    public static List<ServerData> arrange(List<ServerData> servers) {
        List<ServerData> shown = new ArrayList<>();
        for (ServerData server : servers) {
            if (isShown(server)) {
                shown.add(server);
            }
        }
        if (CONFIG.tab == BrowserTab.RECENT) {
            shown.sort(Comparator.comparingInt((ServerData server) -> CONFIG.recentlyPlayed.indexOf(key(server))));
        } else {
            shown.sort(comparator(CONFIG.sort, System.currentTimeMillis()));
        }
        return shown;
    }

    public static void recordPing(ServerData server, long nowMillis) {
        int online = onlinePlayers(server);
        if (online < 0) {
            return;
        }
        Integer previous = LAST_ONLINE.put(key(server), online);
        LAST_DELTA.put(key(server), previous == null ? 0 : online - previous);
        PlayerHistory.record(key(server), nowMillis, online);
    }

    public static int lastDelta(ServerData server) {
        return LAST_DELTA.getOrDefault(key(server), 0);
    }

    public static @Nullable ServerCategory categoryOverride(ServerData server) {
        return CONFIG.categoryOverrides.get(key(server));
    }
}
