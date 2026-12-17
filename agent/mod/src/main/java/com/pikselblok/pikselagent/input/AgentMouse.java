package com.pikselblok.pikselagent.input;

import com.google.gson.JsonObject;
import com.pikselblok.pikselagent.input.mixin.MouseHandlerInputAccessor;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import java.util.Set;
import net.minecraft.client.InputType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import org.jspecify.annotations.Nullable;

/**
 * Mouse actions of the agent. Buttons and wheel go through MouseHandler.onButton/onScroll like a real mouse; moves
 * and drags call the screen directly, because the handler only forwards motion while the window has focus.
 * Client thread only.
 */
final class AgentMouse {
    private AgentMouse() {}

    static JsonObject move(Minecraft minecraft, double x, double y) {
        Screen screen = InputDispatch.requireScreen(minecraft,
                "with no screen the cursor is captured by the camera; use /look to turn");
        moveOver(minecraft, screen, x, y);
        JsonObject json = ScreenElementJson.point(minecraft, screen, x, y);
        json.add("screen", ScreenElementJson.screenSummary(screen));
        return json;
    }

    static JsonObject click(
            Minecraft minecraft, @Nullable Double x, @Nullable Double y, int apiButton, boolean doubleClick,
            Set<ModifierKey> modifiers) {
        MouseButtonInfo buttonInfo = InputDispatch.buttonInfo(apiButton, modifiers);
        Screen before = GameVersionBridge.currentScreen(minecraft);
        if (before != null) {
            moveOver(minecraft, before, requireCoordinate(x, "x"), requireCoordinate(y, "y"));
        }
        // A real double click is two clicks inside 250 ms; MouseHandler sees the second one as the double click.
        int clicks = doubleClick ? 2 : 1;
        for (int click = 0; click < clicks; click++) {
            pressButton(minecraft, buttonInfo, InputDispatch.ACTION_PRESS);
            pressButton(minecraft, buttonInfo, InputDispatch.ACTION_RELEASE);
        }
        JsonObject json = afterAction(minecraft, before);
        if (before == null) {
            json.addProperty("deliveredTo", "key mappings (no screen): left = attack, right = use, middle = pick block");
        }
        return json;
    }

    static JsonObject drag(
            Minecraft minecraft, double fromX, double fromY, double toX, double toY, int apiButton, int steps,
            Set<ModifierKey> modifiers) {
        Screen screen = InputDispatch.requireScreen(minecraft, "drags need a screen");
        MouseButtonInfo buttonInfo = InputDispatch.buttonInfo(apiButton, modifiers);
        GuiPointMath.requireInsideGui(toX, toY,
                minecraft.getWindow().getGuiScaledWidth(), minecraft.getWindow().getGuiScaledHeight());
        moveOver(minecraft, screen, fromX, fromY);
        pressButton(minecraft, buttonInfo, InputDispatch.ACTION_PRESS);
        double previousX = fromX;
        double previousY = fromY;
        int stepsDone = 0;
        for (GuiPointMath.GuiPoint point : GuiPointMath.dragPoints(fromX, fromY, toX, toY, steps)) {
            Screen current = GameVersionBridge.currentScreen(minecraft);
            if (current != screen) {
                break;
            }
            InputDispatch.placeCursor(minecraft, point.x(), point.y());
            current.mouseMoved(point.x(), point.y());
            current.mouseDragged(
                    new MouseButtonEvent(point.x(), point.y(), buttonInfo), point.x() - previousX, point.y() - previousY);
            current.afterMouseMove();
            previousX = point.x();
            previousY = point.y();
            stepsDone++;
        }
        pressButton(minecraft, buttonInfo, InputDispatch.ACTION_RELEASE);
        JsonObject json = afterAction(minecraft, screen);
        json.addProperty("steps", stepsDone);
        return json;
    }

    static JsonObject scroll(Minecraft minecraft, @Nullable Double x, @Nullable Double y, double amount, boolean horizontal) {
        Screen before = GameVersionBridge.currentScreen(minecraft);
        if (before != null) {
            moveOver(minecraft, before, requireCoordinate(x, "x"), requireCoordinate(y, "y"));
        } else if (minecraft.player == null) {
            throw new IllegalStateException("no screen and no player: nothing takes the wheel");
        }
        InputDispatch.mouse(minecraft).pikselblok$onScroll(
                InputDispatch.windowHandle(minecraft), horizontal ? amount : 0, horizontal ? 0 : amount);
        JsonObject json = afterAction(minecraft, before);
        if (before == null && minecraft.player != null) {
            json.addProperty("selectedHotbarSlot", minecraft.player.getInventory().getSelectedSlot());
        }
        return json;
    }

    private static void moveOver(Minecraft minecraft, Screen screen, double x, double y) {
        InputDispatch.placeCursor(minecraft, x, y);
        // 26.x widgets only show hover while the last input came from the mouse.
        minecraft.setLastInputType(InputType.MOUSE);
        screen.mouseMoved(x, y);
        screen.afterMouseMove();
    }

    private static void pressButton(Minecraft minecraft, MouseButtonInfo buttonInfo, int action) {
        MouseHandlerInputAccessor mouse = InputDispatch.mouse(minecraft);
        mouse.pikselblok$onButton(InputDispatch.windowHandle(minecraft), buttonInfo, action);
    }

    /** Screen after the action (a click may open or close one) and what is under the cursor now. */
    private static JsonObject afterAction(Minecraft minecraft, @Nullable Screen before) {
        Screen after = GameVersionBridge.currentScreen(minecraft);
        JsonObject json = new JsonObject();
        json.addProperty("ok", true);
        json.addProperty("screenChanged", after != before);
        json.add("screen", ScreenElementJson.screenSummary(after));
        if (after != null) {
            double cursorX = InputDispatch.cursorGuiX(minecraft);
            double cursorY = InputDispatch.cursorGuiY(minecraft);
            json.add("underCursor", ScreenElementJson.point(minecraft, after, cursorX, cursorY));
        }
        return json;
    }

    private static double requireCoordinate(@Nullable Double value, String name) {
        if (value == null) {
            throw new IllegalArgumentException(name + " is required while a screen is open (GUI coordinates)");
        }
        return value;
    }
}
