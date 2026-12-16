package com.pikselblok.pikselagent.camera;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.ClientThread;
import com.pikselblok.pikselagent.JsonSchema;
import com.pikselblok.pikselagent.RouteTable;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import net.minecraft.client.Minecraft;

/** HUD visibility and joining a server: what the build lab drives its camera clients with. */
public final class CameraRoutes {
    private CameraRoutes() {}

    public static void register(RouteTable table) {
        Minecraft minecraft = Minecraft.getInstance();
        table.register("/hud",
                "Hide or show the whole HUD, the same switch as F1 (build lab cameras shoot without it). Without"
                        + " hidden it only reports. Returns {hidden}. To read what the HUD shows, use /screen/hud.",
                JsonSchema.object().bool("hidden", "true hides the HUD, false shows it", false).build(),
                false,
                request -> ClientThread.call(() -> {
                    if (request.has("hidden")) {
                        setHudHidden(minecraft, request.optionalBoolean("hidden", false));
                    }
                    JsonObject state = new JsonObject();
                    state.addProperty("hidden", GameVersionBridge.isHudHidden(minecraft));
                    return state;
                }));
        table.register("/connect",
                "Join a server from the title or disconnected screen; fails while already connected. Returns at once:"
                        + " poll /state until connected is true.",
                JsonSchema.object().string("address", "host:port, e.g. 127.0.0.1:25600", true).build(),
                false,
                request -> {
                    String address = request.requiredString("address");
                    JsonObject answer = new JsonObject();
                    answer.addProperty("ok", ClientThread.call(() -> ConnectionController.connect(minecraft, address)));
                    return answer;
                });
    }

    private static void setHudHidden(Minecraft minecraft, boolean hidden) {
        // Hud only exposes toggle(), the same switch as F1.
        if (GameVersionBridge.isHudHidden(minecraft) != hidden) {
            GameVersionBridge.toggleHud(minecraft);
        }
    }
}
