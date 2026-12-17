package com.pikselblok.pikselagent.session;

import com.pikselblok.pikselagent.AgentClientMod;
import com.pikselblok.pikselagent.camera.ConnectionController;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/**
 * Leaves, switches and quits like the pause menu and title screen buttons. Leaving a singleplayer world blocks the
 * client thread until the integrated server has saved (longer than the API's client-thread wait), so every action is
 * only scheduled and the caller polls /state.
 */
final class SessionController {
    // Lets the HTTP answer leave the process before the JVM starts shutting down.
    private static final long QUIT_DELAY_MILLIS = 300;

    private SessionController() {}

    /** Client thread only. */
    static boolean isInSession(Minecraft minecraft) {
        return minecraft.level != null
                || minecraft.getConnection() != null
                || GameVersionBridge.currentScreen(minecraft) instanceof ConnectScreen;
    }

    static String scheduleDisconnect(Minecraft minecraft) {
        if (!isInSession(minecraft)) {
            return "not connected and not in a world; nothing to leave";
        }
        boolean singleplayer = minecraft.isLocalServer();
        minecraft.execute(() -> leave(minecraft));
        return (singleplayer ? "saving and leaving the singleplayer world" : "disconnecting")
                + "; poll /state until connected is false";
    }

    static String scheduleSwitch(Minecraft minecraft, String address) {
        if (!ServerAddress.isValidAddress(address)) {
            throw new IllegalArgumentException("invalid address " + address);
        }
        boolean wasInSession = isInSession(minecraft);
        minecraft.execute(() -> {
            try {
                if (isInSession(minecraft)) {
                    leave(minecraft);
                }
                ConnectionController.connect(minecraft, address);
            } catch (RuntimeException exception) {
                AgentClientMod.LOGGER.error("server switch to {} failed", address, exception);
            }
        });
        return (wasInSession ? "leaving the current session, then " : "") + "connecting to " + address
                + "; poll /state until connected is true";
    }

    static String scheduleQuit(Minecraft minecraft) {
        CompletableFuture.runAsync(
                () -> minecraft.execute(minecraft::stop), CompletableFuture.delayedExecutor(QUIT_DELAY_MILLIS, TimeUnit.MILLISECONDS));
        return "closing the game";
    }

    private static void leave(Minecraft minecraft) {
        minecraft.disconnectFromWorld(ClientLevel.DEFAULT_QUIT_MESSAGE);
    }
}
