package com.pikselblok.pikselagent.camera;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/** Joins a server from a disconnected client (title or disconnected screen). Must run on the client thread. */
public final class ConnectionController {
    private ConnectionController() {}

    public static boolean isConnected(Minecraft minecraft) {
        return minecraft.level != null && minecraft.getConnection() != null;
    }

    public static String connect(Minecraft minecraft, String address) {
        if (isConnected(minecraft)) {
            throw new IllegalStateException("already connected to " + currentAddress(minecraft));
        }
        if (!ServerAddress.isValidAddress(address)) {
            throw new IllegalArgumentException("invalid address " + address);
        }
        ServerData serverData = savedServerOrNew(minecraft, address);
        ConnectScreen.startConnecting(
                new JoinMultiplayerScreen(new TitleScreen()),
                minecraft,
                ServerAddress.parseString(address),
                serverData,
                false,
                null);
        return "connecting to " + address;
    }

    // Joining the server list's own entry keeps per-server settings, such as the protocol version ViaFabricPlus is
    // told to use for that server, exactly as when a player clicks the row.
    private static ServerData savedServerOrNew(Minecraft minecraft, String address) {
        ServerList servers = new ServerList(minecraft);
        servers.load();
        for (int index = 0; index < servers.size(); index++) {
            ServerData server = servers.get(index);
            if (server.ip.equalsIgnoreCase(address)) {
                return server;
            }
        }
        return new ServerData("agent-client", address, ServerData.Type.OTHER);
    }

    static String currentAddress(Minecraft minecraft) {
        ServerData server = minecraft.getCurrentServer();
        return server == null ? "" : server.ip;
    }
}
