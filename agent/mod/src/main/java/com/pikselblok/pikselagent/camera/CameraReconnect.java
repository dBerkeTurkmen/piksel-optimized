package com.pikselblok.pikselagent.camera;

import com.pikselblok.pikselagent.AgentClientMod;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DisconnectedScreen;

/**
 * Build lab cameras rejoin by themselves: Gate drops them whenever the build server stops, and the disconnected screen
 * would wait for a click that never comes. It only acts on that screen, so the game's own quick play join at startup is
 * left alone, and it keeps retrying while the server is still down.
 */
public final class CameraReconnect {
    private static final long RETRY_INTERVAL_MILLIS = 5_000;

    private final String address;
    private long nextAttemptMillis;

    private CameraReconnect(String address) {
        this.address = address;
    }

    /** The build lab CLI sets {@code -Dpikselblok.cameraServer=host:port} on camera clients only. */
    public static void registerIfConfigured() {
        String address = System.getProperty("pikselblok.cameraServer");
        if (address == null || address.isBlank()) {
            return;
        }
        CameraReconnect reconnect = new CameraReconnect(address);
        ClientTickEvents.END_CLIENT_TICK.register(reconnect::onEndTick);
        AgentClientMod.LOGGER.info("Camera rejoins {} after every disconnect", address);
    }

    private void onEndTick(Minecraft minecraft) {
        long now = System.currentTimeMillis();
        if (!(GameVersionBridge.currentScreen(minecraft) instanceof DisconnectedScreen)) {
            // The first attempt waits a full interval after the drop, so a server that is going down is gone by then.
            nextAttemptMillis = now + RETRY_INTERVAL_MILLIS;
            return;
        }
        if (now < nextAttemptMillis) {
            return;
        }
        nextAttemptMillis = now + RETRY_INTERVAL_MILLIS;
        AgentClientMod.LOGGER.info("Camera disconnected, rejoining {}", address);
        try {
            ConnectionController.connect(minecraft, address);
        } catch (RuntimeException failure) {
            // An exception thrown from a tick listener would crash the client.
            AgentClientMod.LOGGER.warn("Camera could not rejoin {}", address, failure);
        }
    }
}
