package com.pikselblok.pikselagent.screen;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.Window;
import com.pikselblok.pikselagent.ClientThread;
import com.pikselblok.pikselagent.JsonSchema;
import com.pikselblok.pikselagent.RouteTable;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import net.minecraft.client.Minecraft;

/** Reads and changes the window size and GUI scale, so UI layouts can be checked at every scale without a human. */
public final class DisplayRoutes {
    private DisplayRoutes() {}

    public static void register(RouteTable table) {
        Minecraft minecraft = Minecraft.getInstance();
        table.register("/display",
                "Window and GUI size now: {windowWidth, windowHeight (framebuffer px), guiScaleOption (0 = auto),"
                        + " guiScale (the scale in use), guiWidth, guiHeight (GUI px, what screens are laid out in)}.",
                JsonSchema.empty(), true,
                request -> ClientThread.call(() -> readDisplay(minecraft)));
        table.register("/display/set",
                "Change the GUI scale option and/or the window size, like the video settings and dragging the window"
                        + " edge (the option is not saved to options.txt). The window resize lands a frame or two"
                        + " later: read /display until windowWidth/windowHeight match. guiScale is clamped to what the"
                        + " window allows at the moment of the call, so after a resize set it in a second call. Returns"
                        + " /display as it is right after the change.",
                JsonSchema.object()
                        .integer("guiScale", "GUI scale option: 0 = auto, 1-6 (clamped by the window like vanilla)", false)
                        .integer("windowWidth", "Window client width in px (min 320); give with windowHeight", false)
                        .integer("windowHeight", "Window client height in px (min 240); give with windowWidth", false)
                        .build(),
                false,
                request -> ClientThread.call(() -> {
                    Window window = minecraft.getWindow();
                    if (request.has("windowWidth") || request.has("windowHeight")) {
                        int width = Math.max(320, request.requiredInt("windowWidth"));
                        int height = Math.max(240, request.requiredInt("windowHeight"));
                        GameVersionBridge.resizeWindow(window, width, height);
                    }
                    if (request.has("guiScale")) {
                        minecraft.options.guiScale().set(Math.max(0, request.requiredInt("guiScale")));
                        GameVersionBridge.applyGuiScaleOption(minecraft);
                    }
                    return readDisplay(minecraft);
                }));
    }

    private static JsonObject readDisplay(Minecraft minecraft) {
        Window window = minecraft.getWindow();
        JsonObject json = new JsonObject();
        json.addProperty("windowWidth", window.getWidth());
        json.addProperty("windowHeight", window.getHeight());
        json.addProperty("guiScaleOption", minecraft.options.guiScale().get());
        json.addProperty("guiScale", window.getGuiScale());
        json.addProperty("guiWidth", window.getGuiScaledWidth());
        json.addProperty("guiHeight", window.getGuiScaledHeight());
        return json;
    }
}
