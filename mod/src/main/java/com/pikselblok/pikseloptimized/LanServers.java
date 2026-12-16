package com.pikselblok.pikseloptimized;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.server.LanServer;
import net.minecraft.client.server.LanServerDetection;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Worlds opened to LAN, shown in the All and Local tabs like saved servers but never written to servers.dat. */
final class LanServers {
    private static final Logger LOGGER = LoggerFactory.getLogger("piksel-optimized");

    private final LanServerDetection.LanServerList found = new LanServerDetection.LanServerList();
    private final Map<String, ServerData> servers = new LinkedHashMap<>();
    private LanServerDetection.@Nullable LanServerDetector detector;

    void start() {
        if (detector != null) {
            return;
        }
        try {
            detector = new LanServerDetection.LanServerDetector(found);
            detector.start();
        } catch (IOException exception) {
            LOGGER.warn("Unable to start LAN server detection", exception);
        }
    }

    void stop() {
        if (detector != null) {
            detector.interrupt();
            detector = null;
        }
    }

    void tick() {
        List<LanServer> current = found.takeDirtyServers();
        if (current == null) {
            return;
        }
        Map<String, ServerData> previous = new LinkedHashMap<>(servers);
        servers.clear();
        for (LanServer lan : current) {
            ServerData server = previous.get(lan.getAddress());
            servers.put(lan.getAddress(), server != null ? server : new ServerData(lan.getMotd(), lan.getAddress(), ServerData.Type.LAN));
        }
    }

    List<ServerData> servers() {
        return new ArrayList<>(servers.values());
    }
}
