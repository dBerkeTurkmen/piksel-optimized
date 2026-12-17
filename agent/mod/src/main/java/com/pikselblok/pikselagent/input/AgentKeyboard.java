package com.pikselblok.pikselagent.input;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import com.pikselblok.pikselagent.version.GameVersionBridge;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;

/**
 * Raw keyboard input of the agent through KeyboardHandler.keyPress/charTyped, so the open screen, global keys, F3
 * combos and key mappings see it as a real key. Everything except the scheduled release runs on the client thread.
 */
final class AgentKeyboard {
    static final int MAX_HOLD_MILLIS = 30_000;
    private static final String ENTER_KEY = KeyNames.KEYBOARD_PREFIX + "enter";

    private final ScheduledExecutorService releaseScheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "piksel-agent-raw-key-release");
        thread.setDaemon(true);
        return thread;
    });

    JsonObject combo(Minecraft minecraft, List<String> requestedKeys, Set<ModifierKey> modifiers, int holdMillis) {
        if (holdMillis < 0 || holdMillis > MAX_HOLD_MILLIS) {
            throw new IllegalArgumentException("holdMs must be 0-" + MAX_HOLD_MILLIS);
        }
        List<String> vanillaNames = new ArrayList<>();
        for (String requestedKey : requestedKeys) {
            vanillaNames.add(KeyNames.vanillaKeyName(requestedKey));
        }
        KeyComboPlan plan = KeyComboPlan.of(vanillaNames, modifiers);
        // Resolve every key before sending anything, so a bad name cannot leave a key held down.
        for (String vanillaName : vanillaNames) {
            InputDispatch.keyboardKey(vanillaName);
        }
        Screen before = GameVersionBridge.currentScreen(minecraft);
        sendStrokes(minecraft, plan.presses());
        if (holdMillis == 0) {
            sendStrokes(minecraft, plan.releases());
        } else {
            releaseScheduler.schedule(
                    () -> minecraft.execute(() -> sendStrokes(minecraft, plan.releases())),
                    holdMillis,
                    TimeUnit.MILLISECONDS);
        }
        JsonObject json = new JsonObject();
        json.addProperty("ok", true);
        JsonArray keys = new JsonArray();
        for (String vanillaName : vanillaNames) {
            JsonObject keyJson = new JsonObject();
            keyJson.addProperty("name", vanillaName);
            keyJson.addProperty("code", InputDispatch.keyboardKey(vanillaName).getValue());
            keys.add(keyJson);
        }
        json.add("keys", keys);
        json.addProperty("codeSystem", InputVersionBridge.KEY_CODE_SYSTEM);
        json.addProperty("released", holdMillis == 0 ? "now" : "in " + holdMillis + " ms");
        addScreenChange(minecraft, before, json);
        return json;
    }

    static JsonObject type(Minecraft minecraft, String text, boolean pressEnter) {
        Screen screen = InputDispatch.requireScreen(minecraft,
                "typed text goes to the open screen; open chat first with /key/press {\"key\":\"t\"}");
        int characters = 0;
        int enters = 0;
        for (int index = 0; index < text.length(); ) {
            int codepoint = text.codePointAt(index);
            index += Character.charCount(codepoint);
            if (codepoint == '\r') {
                continue;
            }
            if (codepoint == '\n') {
                // Line breaks in books and multi-line boxes are the Enter key; there is no newline character event.
                tapKey(minecraft, ENTER_KEY);
                enters++;
            } else {
                InputDispatch.sendCharacter(minecraft, codepoint);
                characters++;
            }
        }
        JsonObject json = new JsonObject();
        json.addProperty("ok", true);
        json.addProperty("characters", characters);
        json.addProperty("enterPresses", enters + (pressEnter ? 1 : 0));
        Screen afterTyping = GameVersionBridge.currentScreen(minecraft);
        if (afterTyping != null) {
            JsonObject focused = ScreenElementJson.focused(afterTyping);
            if (focused != null) {
                json.add("focused", focused);
            }
        }
        if (pressEnter) {
            tapKey(minecraft, ENTER_KEY);
        }
        addScreenChange(minecraft, screen, json);
        return json;
    }

    private static void tapKey(Minecraft minecraft, String vanillaName) {
        InputConstants.Key key = InputDispatch.keyboardKey(vanillaName);
        InputDispatch.sendKey(minecraft, key, InputDispatch.ACTION_PRESS, EnumSet.noneOf(ModifierKey.class));
        InputDispatch.sendKey(minecraft, key, InputDispatch.ACTION_RELEASE, EnumSet.noneOf(ModifierKey.class));
    }

    private static void sendStrokes(Minecraft minecraft, List<KeyComboPlan.KeyStroke> strokes) {
        for (KeyComboPlan.KeyStroke stroke : strokes) {
            InputDispatch.sendKey(
                    minecraft,
                    InputDispatch.keyboardKey(stroke.vanillaKeyName()),
                    stroke.press() ? InputDispatch.ACTION_PRESS : InputDispatch.ACTION_RELEASE,
                    stroke.modifiers());
        }
    }

    private static void addScreenChange(Minecraft minecraft, @Nullable Screen before, JsonObject json) {
        Screen after = GameVersionBridge.currentScreen(minecraft);
        json.addProperty("screenChanged", after != before);
        json.add("screen", ScreenElementJson.screenSummary(after));
    }
}
