package com.pikselblok.pikseloptimized;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Some networks advertise 26.4 but break on it (2026-12-14, Velocity-CTD: unknown packet ids or a truncated update_tags
 * after a server switch, or a login stuck at "Encrypting"), while the same servers work when ViaFabricPlus speaks 26.3
 * to them. After such a failure the server is pinned to 26.3 through ViaFabricPlus's per-server version, so the next
 * join works; every other server keeps the global setting (Auto Detect).
 *
 * <p>Main thread only: connect, play login and the disconnected screen all run there.
 */
public final class ProtocolFallback {
    static final String FALLBACK_VERSION = "26.3";
    private static final boolean VIAFABRICPLUS_LOADED = FabricLoader.getInstance().isModLoaded("viafabricplus");
    private static final Logger LOGGER = LoggerFactory.getLogger("piksel-optimized");

    private static @Nullable String joiningServerIp;
    private static boolean reachedPlay;

    private ProtocolFallback() {}

    public static void onServerListOpened() {
        if (VIAFABRICPLUS_LOADED) {
            ViaFabricPlusBridge.startOnAutoDetectOnce();
        }
    }

    public static void onConnectStarted(ServerData server) {
        onServerListOpened();
        joiningServerIp =
                VIAFABRICPLUS_LOADED && !ViaFabricPlusBridge.hasForcedVersion(server) ? server.ip : null;
        reachedPlay = false;
    }

    public static void onPlayLogin() {
        reachedPlay = true;
    }

    public static void onDisconnected(Component reason) {
        String ip = joiningServerIp;
        if (ip == null) {
            return;
        }
        boolean timedOut = reason.getContents() instanceof TranslatableContents translatable
                && translatable.getKey().equals("disconnect.timeout");
        if (isProtocolFailure(reason.getString(), timedOut, reachedPlay)) {
            joiningServerIp = null;
            pinToFallbackVersion(ip);
        }
    }

    /** A decode or encode error means the two sides disagree on the protocol; a timeout only counts before play. */
    static boolean isProtocolFailure(String reasonText, boolean timedOut, boolean reachedPlay) {
        if (reasonText.contains("DecoderException") || reasonText.contains("EncoderException")) {
            return true;
        }
        return timedOut && !reachedPlay;
    }

    private static void pinToFallbackVersion(String ip) {
        ServerList servers = new ServerList(Minecraft.getInstance());
        servers.load();
        for (int index = 0; index < servers.size(); index++) {
            ServerData server = servers.get(index);
            if (!server.ip.equals(ip)) {
                continue;
            }
            // ViaFabricPlus saves the forced version with the entry in servers.dat.
            ViaFabricPlusBridge.forceVersion(server, FALLBACK_VERSION);
            servers.save();
            LOGGER.info("{} failed on the native protocol; ViaFabricPlus now joins it as {}", ip, FALLBACK_VERSION);
            return;
        }
    }
}
