package com.pikselblok.pikselagent.session;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.ClientThread;
import com.pikselblok.pikselagent.JsonSchema;
import com.pikselblok.pikselagent.RouteTable;
import net.minecraft.client.Minecraft;

/** Leaving, switching and closing the game session; the singleplayer world routes are in {@link SingleplayerWorldRoutes}. */
public final class SessionRoutes {
    private SessionRoutes() {}

    public static void register(RouteTable table) {
        SingleplayerWorldRoutes.register(table);
        Minecraft minecraft = Minecraft.getInstance();
        table.register("/disconnect",
                "Leave the current server or singleplayer world like the pause menu's Disconnect / Save and Quit"
                        + " (a singleplayer world is saved first, which can take seconds). Returns at once with a"
                        + " status text; poll /state until connected is false (the title or multiplayer screen is"
                        + " then open). Does nothing when not connected.",
                JsonSchema.empty(), false,
                request -> answer(ClientThread.call(() -> SessionController.scheduleDisconnect(minecraft))));
        table.register("/server/switch",
                "Leave the current server or world if any, then join another server. Returns at once; poll /state"
                        + " until connected is true and server.address shows the new server. Fails on a malformed"
                        + " address. Use /server/ping first to check a server is up.",
                JsonSchema.object().string("address", "host or host:port, e.g. play.example.net or 127.0.0.1:25600", true).build(),
                false,
                request -> answer(ClientThread.call(
                        () -> SessionController.scheduleSwitch(minecraft, request.requiredString("address")))));
        table.register("/quit",
                "Close the game like the Quit Game button (Minecraft.stop; a singleplayer world is saved by the normal"
                        + " shutdown). The control API goes away with the game, so nothing can be polled afterwards."
                        + " Requires confirm true.",
                JsonSchema.object().bool("confirm", "Must be true, otherwise nothing happens", true).build(),
                false,
                request -> {
                    if (!request.optionalBoolean("confirm", false)) {
                        throw new IllegalArgumentException("quit needs {\"confirm\": true}");
                    }
                    return answer(SessionController.scheduleQuit(minecraft));
                });
    }

    static JsonObject answer(String text) {
        JsonObject json = new JsonObject();
        json.addProperty("ok", text);
        return json;
    }
}
